package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;

import io.quarkus.builder.BuildChainBuilder;
import io.quarkus.builder.BuildContext;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * The extension registers the source types of sampling entities for reflection. The framework loads
 * them by name at start, and a native image finds by name only the registered classes.
 * <p>
 * The check runs as an extra build step that reads the registrations. A failed check fails the
 * build, and then the test fails too.
 */
class SamplingSourceReflectionTest {

	private static final String FEATURE = "sampling-source-reflection-check";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Monitor.class,
			Clock.class,
			Probe.class,
			ProbeSim.class))
		.addBuildChainCustomizer(SamplingSourceReflectionTest::addCheck);

	/**
	 * Device with two sources. One is a class, the other is an interface with a simulated bean.
	 */
	@HaDevice(
		id = "monitor",
		name = "Monitor")
	static class Monitor {

		/**
		 * Sampled from a class.
		 */
		@Sampling(every = "1s")
		@Sensor(
			name = "Uptime",
			unit = "s")
		State<Long> uptime = Source.of(Clock::uptime);

		/**
		 * Sampled from an interface.
		 */
		@Sampling(every = "1s")
		@Sensor(
			name = "Temperature",
			unit = "°C")
		State<Double> temperature = Source.of(Probe::temperature);
	}

	/**
	 * Source that is a class.
	 */
	@Singleton
	static class Clock {

		/**
		 * Returns the uptime.
		 *
		 * @return Uptime in seconds
		 */
		long uptime() {
			return 1;
		}
	}

	/**
	 * Source that is an interface.
	 */
	interface Probe {

		/**
		 * Returns the temperature.
		 *
		 * @return Temperature in degrees Celsius
		 */
		double temperature();
	}

	/**
	 * Simulated probe.
	 */
	@Singleton
	static class ProbeSim implements Probe {

		/**
		 * Returns a constant temperature.
		 *
		 * @return Temperature in degrees Celsius
		 */
		@Override
		public double temperature() {
			return 21;
		}
	}

	@Test
	void test_registersSourceTypesForReflection() {
		// The build step below did the check, so the started application is the proof.
	}

	private static void addCheck(final BuildChainBuilder chain) {
		chain
			.addBuildStep(SamplingSourceReflectionTest::check)
			.consumes(ReflectiveClassBuildItem.class)
			.produces(FeatureBuildItem.class)
			.build();
	}

	private static void check(final BuildContext context) {

		final var registeredClasses = context
			.consumeMulti(ReflectiveClassBuildItem.class)
			.stream()
			.map(ReflectiveClassBuildItem::getClassNames)
			.flatMap(Collection::stream)
			.toList();

		assertThat(registeredClasses).contains(
			Clock.class.getName(),
			Probe.class.getName());

		context.produce(new FeatureBuildItem(FEATURE));
	}
}
