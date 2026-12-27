package com.github.sarxos.ha.deployment.websocket;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.websockets.next.BasicWebSocketConnector;
import jakarta.inject.Inject;

/**
 * A browser gets the state of a reducer as its name, in the snapshot and in each change.
 */
class WebSocketReducerTest {

	private static final EntityAddress POWER = new EntityAddress("fan", "power");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Fan.class,
			Speed.class,
			Speed.Stopped.class,
			Speed.Turning.class));

	/**
	 * A fan that turns while the power is ON.
	 */
	@HaDevice(
		id = "fan",
		name = "Fan")
	static class Fan {

		/**
		 * The power.
		 */
		@Switch(name = "Power")
		State<Boolean> power;

		/**
		 * Follows the power.
		 *
		 * @param speed the current state
		 * @param power the power
		 * @param now the time of the step
		 * @return The next state
		 */
		@Reducer(
			name = "Speed",
			initial = Speed.Stopped.class)
		Speed speed(final Speed speed, @Entity("power") final boolean power, final Instant now) {
			return switch (speed) {
				case Speed.Stopped _ when power -> new Speed.Turning(now);
				case Speed.Turning _ when !power -> new Speed.Stopped();
				default -> speed;
			};
		}
	}

	/**
	 * State of the reducer of the fan.
	 */
	sealed interface Speed {

		/**
		 * The fan stands still.
		 */
		record Stopped() implements Speed {}

		/**
		 * The fan turns.
		 *
		 * @param since the time of the start
		 */
		record Turning(Instant since) implements Speed {}
	}

	@Inject
	DeviceRegistry registry;

	@TestHTTPResource("/")
	URI uri;

	@Test
	void test_sendsNameOfState() {

		final var messages = new CopyOnWriteArrayList<String>();
		final var connection = BasicWebSocketConnector
			.create()
			.baseUri(uri)
			.path("/ws/device")
			.onTextMessage((_, message) -> messages.add(message))
			.connectAndAwait();

		try {

			awaitMessage(messages, "\"value\":\"Stopped\"");

			registry.command(POWER, "ON", "test");

			awaitMessage(messages, "\"value\":\"Turning\"");

		} finally {
			connection.closeAndAwait();
		}
	}

	private static void awaitMessage(final List<String> messages, final String text) {
		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(messages).anySatisfy(message -> assertThat(message).contains(text)));
	}
}
