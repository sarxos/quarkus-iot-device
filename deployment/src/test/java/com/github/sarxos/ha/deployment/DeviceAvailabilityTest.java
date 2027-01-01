package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.mqtt.Topics;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * The probe of a freezer is broken at the start, so the freezer does not start. The broker still has
 * its temperature from before the restart. Home Assistant would show it as if it were current, so the
 * freezer is unavailable until the probe works. The other device of the application is available all
 * the time.
 */
class DeviceAvailabilityTest {

	private static final String ONLINE = "online";
	private static final String OFFLINE = "offline";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(Freezer.class, Lamp.class, Thermometer.class, RetainedStates.class));

	@HaDevice(
		id = Freezer.ID,
		name = "Freezer")
	static class Freezer {

		static final String ID = "freezer";

		@Sampling(every = "1s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Thermometer::read);
	}

	@HaDevice(
		id = Lamp.ID,
		name = "Lamp")
	static class Lamp {

		static final String ID = "lamp";

		@Transient
		@Switch(name = "Light")
		State<Boolean> light;
	}

	/**
	 * A thermometer that is disconnected at first.
	 */
	@Singleton
	static class Thermometer {

		volatile boolean isConnected;

		double read() {

			if (!isConnected) {
				throw new IllegalStateException("The thermometer is disconnected");
			}

			return -18;
		}
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<Freezer> probe;

	@Inject
	Thermometer thermometer;

	@Inject
	Topics topics;

	@Test
	void test_deviceIsAvailableOnlyWhenReady() {

		final var application = topics.availability();
		final var freezer = topics.availability(Freezer.ID);
		final var lamp = topics.availability(Lamp.ID);
		final var config = topics.discovery("sensor", Freezer.ID, "temperature");

		assertThat(RetainedStates.publishedTo(mqtt, application)).last().isEqualTo(ONLINE);
		assertThat(RetainedStates.publishedTo(mqtt, lamp)).last().isEqualTo(ONLINE);
		assertThat(RetainedStates.publishedTo(mqtt, freezer)).isNotEmpty().containsOnly(OFFLINE);
		assertThat(RetainedStates.sentTo(mqtt, freezer)).allMatch(RetainedStates::isRetained);

		// Home Assistant checks both topics.

		assertThat(RetainedStates.publishedTo(mqtt, config))
			.last()
			.asString()
			.contains("""
				"availability":[{"topic":"%s"},{"topic":"%s"}],"availability_mode":"all\""""
				.formatted(application, freezer));

		// The heartbeat repeats the availability, and the freezer is still not ready.

		probe.advance(ofSeconds(60));

		assertThat(RetainedStates.publishedTo(mqtt, freezer))
			.hasSizeGreaterThan(1)
			.containsOnly(OFFLINE);

		thermometer.isConnected = true;

		probe.advance(ofSeconds(1));

		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(RetainedStates.publishedTo(mqtt, freezer))
				.last()
				.isEqualTo(ONLINE));

		assertThat(RetainedStates.published(mqtt, Freezer.ID, "temperature")).contains("-18");
	}
}
