package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;


/**
 * An observer of the first change after the start sets an entity whose own change still waits. The
 * observers get one event for that entity, from the value before the start to the newest one.
 */
class RestoreHeldChangeTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(Oven.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	/**
	 * An oven that keeps its maximum above its minimum.
	 */
	@HaDevice(
		id = Oven.ID,
		name = "Oven")
	static class Oven {

		static final String ID = "oven";

		final List<String> changes = new CopyOnWriteArrayList<>();

		@Numeric(
			name = "Low",
			max = 100,
			initial = 1)
		State<Double> low;

		@Numeric(
			name = "High",
			max = 100,
			initial = 10)
		State<Double> high;

		void onLow(@Observes @Entity("low") final Changed<Double> change) {
			high.set(change.newValue() + 13);
		}

		void onHigh(@Observes @Entity("high") final Changed<Double> change) {
			changes.add(change.oldValue() + " -> " + change.newValue());
		}
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	Oven oven;

	@Test
	void test_joinsNewChangeWithHeldOne() {

		RetainedStates.deliver(mqtt, Oven.ID, "low", "5");
		RetainedStates.deliver(mqtt, Oven.ID, "high", "15");

		await()
			.atMost(ofSeconds(5))
			.until(() -> !RetainedStates.published(mqtt, Oven.ID, "high").isEmpty());

		assertThat(oven.high.get()).isEqualTo(18);
		assertThat(oven.changes).containsExactly("10.0 -> 18.0");

		// The held change is gone, so the next one goes out at once.

		oven.high.set(20.0);

		assertThat(oven.changes).containsExactly("10.0 -> 18.0", "18.0 -> 20.0");
	}
}
