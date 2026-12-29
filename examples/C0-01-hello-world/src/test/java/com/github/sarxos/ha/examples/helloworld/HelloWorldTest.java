package com.github.sarxos.ha.examples.helloworld;

import static com.github.sarxos.ha.examples.helloworld.HelloWorldMeta.Entities.SYSTEM_LOAD;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The load comes from the real computer, so the test does not know the exact value. It checks that
 * the framework reads the sensor and that the value is a percentage.
 */
@QuarkusTest
class HelloWorldTest {

	/**
	 * Value that a reading never gives, because the load is never negative.
	 */
	private static final long STALE = -1;

	@Inject
	DeviceProbe<HelloWorld> probe;

	@Test
	void test_readsSystemLoadInPercent() {

		probe
			.set(SYSTEM_LOAD, STALE)
			.advance(ofSeconds(5));

		final Long load = probe.get(SYSTEM_LOAD);

		assertThat(load).isBetween(0L, 100L);
	}
}
