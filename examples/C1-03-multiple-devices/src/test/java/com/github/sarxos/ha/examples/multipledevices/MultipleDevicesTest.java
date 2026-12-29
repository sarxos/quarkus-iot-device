package com.github.sarxos.ha.examples.multipledevices;

import static java.time.Duration.ofMinutes;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Both devices run in one application, and each has its own probe. The values come from the real
 * computer, so the test checks only that they are percents.
 */
@QuarkusTest
class MultipleDevicesTest {

	/**
	 * Value that a reading never gives, because usage is never negative.
	 */
	private static final long STALE = -1;

	@Inject
	DeviceProbe<Processor> processor;

	@Inject
	DeviceProbe<Disk> disk;

	@Test
	void test_devicesHaveOwnIdentifiers() {
		assertThat(processor.deviceId()).isEqualTo("processor");
		assertThat(disk.deviceId()).isEqualTo("disk");
	}

	@Test
	void test_readsBothDevices() {

		processor.set(ProcessorMeta.Entities.USAGE, STALE);
		disk.set(DiskMeta.Entities.USAGE, STALE);

		// All devices share one clock, so one probe moves the time for both of them.

		processor.advance(ofMinutes(1));

		final Long processorUsage = processor.get(ProcessorMeta.Entities.USAGE);
		final Long diskUsage = disk.get(DiskMeta.Entities.USAGE);

		assertThat(processorUsage).isBetween(0L, 100L);
		assertThat(diskUsage).isBetween(0L, 100L);
	}

	@Test
	void test_sameEntityNameStaysSeparate() {

		processor.hold(ProcessorMeta.Entities.USAGE, 7L);
		disk.hold(DiskMeta.Entities.USAGE, 93L);

		processor.expect(ProcessorMeta.Entities.USAGE, 7);
		disk.expect(DiskMeta.Entities.USAGE, 93);

		processor.release(ProcessorMeta.Entities.USAGE);
		disk.release(DiskMeta.Entities.USAGE);
	}
}
