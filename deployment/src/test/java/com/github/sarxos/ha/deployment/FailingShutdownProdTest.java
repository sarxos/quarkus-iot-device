package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.deployment.testutils.TestBroker;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.test.QuarkusProdModeTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;


/**
 * Code of the application fails when the application stops, for example it cannot turn a pump off.
 * After the first failure no other observer of the shutdown event is called, but the application
 * must still publish {@code offline}.
 */
class FailingShutdownProdTest {

	private static final String AVAILABILITY = "home/failing-shutdown-prod/availability";

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, FailingObserver.class))
		.setApplicationName("failing-shutdown-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(Map.of(
			"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
			"mp.messaging.connector.smallrye-mqtt.port", String.valueOf(PORT)));

	/**
	 * Fails when the application stops.
	 */
	@Singleton
	static class FailingObserver {

		void onStop(@Observes final ShutdownEvent event) {
			throw new IllegalStateException("The pump cannot be turned off");
		}
	}

	/**
	 * Stops the application also when the test fails before it does it.
	 */
	@AfterEach
	void stop() {
		TEST.stop();
	}

	@Test
	void test_publishesOfflineWhenAnotherObserverFails() throws Exception {
		try (final var broker = TestBroker.start(PORT)) {

			TEST.start();

			await()
				.atMost(ofSeconds(20))
				.untilAsserted(() -> assertThat(broker.publishedTo(AVAILABILITY)).contains("online"));

			TEST.stop();

			assertThat(broker.publishedTo(AVAILABILITY))
				.last()
				.isEqualTo("offline");
		}
	}
}
