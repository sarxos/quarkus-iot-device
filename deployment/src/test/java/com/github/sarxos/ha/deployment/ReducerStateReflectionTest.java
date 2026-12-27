package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Reducer;

import io.quarkus.builder.BuildChainBuilder;
import io.quarkus.builder.BuildContext;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import io.quarkus.test.QuarkusExtensionTest;


/**
 * The extension registers the states of a reducer for reflection, and the types of their
 * components. Jackson writes and reads them in a native image, and it finds only registered types.
 * <p>
 * The check runs as an extra build step that reads the registrations. A failed check fails the
 * build, and then the test fails too.
 */
class ReducerStateReflectionTest {

	private static final String FEATURE = "reducer-state-reflection-check";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			PumpState.class,
			PumpState.Off.class,
			PumpState.Tripped.class,
			Reading.class,
			Well.class))
		.addBuildChainCustomizer(ReducerStateReflectionTest::addCheck);

	/**
	 * The last measurement before a failure.
	 *
	 * @param level the level
	 */
	record Reading(double level) {}

	/**
	 * The state of a pump.
	 */
	sealed interface PumpState {

		/**
		 * The pump does not run.
		 */
		record Off() implements PumpState {}

		/**
		 * The pump stopped after a failure.
		 *
		 * @param at the time of the failure
		 * @param last the last measurement
		 */
		record Tripped(Instant at, Reading last) implements PumpState {}
	}

	/**
	 * A device with a reducer.
	 */
	@HaDevice(
		id = "well",
		name = "Well")
	static class Well {

		/**
		 * Keeps the state as it is.
		 *
		 * @param pump the current state
		 * @return The same state
		 */
		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@Test
	void test_registersStatesForReflection() {
		// The build step below did the check, so the started application is the proof.
	}

	private static void addCheck(final BuildChainBuilder chain) {
		chain
			.addBuildStep(ReducerStateReflectionTest::check)
			.consumes(ReflectiveClassBuildItem.class)
			.produces(FeatureBuildItem.class)
			.build();
	}

	private static void check(final BuildContext context) {

		final var registrations = context.consumeMulti(ReflectiveClassBuildItem.class);
		final var expected = List.of(PumpState.Off.class, PumpState.Tripped.class, Reading.class);

		for (final var type : expected) {
			assertThat(isRegistered(registrations, type))
				.as(() -> type + " is not registered for reflection")
				.isTrue();
		}

		context.produce(new FeatureBuildItem(FEATURE));
	}

	private static boolean isRegistered(final List<ReflectiveClassBuildItem> registrations, final Class<?> type) {

		final var name = type.getName();

		return registrations
			.stream()
			.filter(ReflectiveClassBuildItem::isConstructors)
			.filter(ReflectiveClassBuildItem::isMethods)
			.filter(ReflectiveClassBuildItem::isFields)
			.anyMatch(registration -> registration.getClassNames().contains(name));
	}
}
