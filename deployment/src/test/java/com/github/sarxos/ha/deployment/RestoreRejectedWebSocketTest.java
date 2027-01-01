package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.websockets.next.BasicWebSocketConnector;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.constraints.AssertTrue;


/**
 * A browser connects while a greenhouse waits for its probe, so it gets the restored value. When the
 * probe works, a rule rejects that value. The value goes back to the initial one without a change,
 * but the browser still learns about it.
 */
class RestoreRejectedWebSocketTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(Greenhouse.class, Thermometer.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	/**
	 * A greenhouse that does not accept a high limit.
	 */
	@HaDevice(
		id = Greenhouse.ID,
		name = "Greenhouse")
	static class Greenhouse {

		static final String ID = "greenhouse";

		@Numeric(
			name = "Limit",
			max = 100,
			initial = 25)
		State<Double> limit;

		@Sampling(every = "1s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Thermometer::read);

		@AssertTrue(message = "The limit is too high.")
		boolean isLimitSafe() {
			return limit.get() <= 30;
		}
	}

	/**
	 * A thermometer that has not measured anything yet.
	 */
	@Singleton
	static class Thermometer {

		volatile Double temperature;

		Double read() {
			return temperature;
		}
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	BasicWebSocketConnector ws;

	@Inject
	DeviceProbe<Greenhouse> probe;

	@Inject
	Thermometer thermometer;

	@TestHTTPResource("/")
	URI uri;

	@Test
	void test_sendsInitialValueWhenRestoredOneIsRejected() {

		RetainedStates.deliver(mqtt, Greenhouse.ID, "limit", "40");

		await()
			.atMost(ofSeconds(5))
			.until(() -> probe.<Double> get("limit") == 40.0);

		final var messages = new CopyOnWriteArrayList<String>();
		final var connection = ws
			.baseUri(uri)
			.path("/ws/device")
			.onTextMessage((_, message) -> messages.add(message))
			.connectAndAwait();

		try {

			awaitMessage(messages, "\"type\":\"snapshot\"", "40.0");

			thermometer.temperature = 20.0;

			probe
				.advance(ofSeconds(1))
				.expect("limit", 25.0);

			awaitMessage(messages, "\"type\":\"changed\"", "\"entity\":\"limit\"", "\"value\":25.0");

		} finally {
			connection.closeAndAwait();
		}
	}

	private static void awaitMessage(final List<String> messages, final String... texts) {
		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(messages)
				.anySatisfy(message -> assertThat(message).contains(texts)));
	}
}
