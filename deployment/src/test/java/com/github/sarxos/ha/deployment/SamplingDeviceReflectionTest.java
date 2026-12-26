package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;

import io.quarkus.builder.BuildChainBuilder;
import io.quarkus.builder.BuildContext;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * The extension registers the class of a device for reflection also when the device inherits its
 * sampling entity from a superclass. The framework loads the device class by name at start, and a
 * native image finds by name only the registered classes.
 * <p>
 * The check runs as an extra build step that reads the registrations. A failed check fails the
 * build, and then the test fails too.
 */
class SamplingDeviceReflectionTest {

	private static final String FEATURE = "sampling-device-reflection-check";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Room.class,
			Cellar.class,
			Probe.class))
		.addBuildChainCustomizer(SamplingDeviceReflectionTest::addCheck);

	/**
	 * A room with a flood probe. It is not a device, the devices extend it.
	 */
	abstract static class Room {

		/**
		 * Whether the floor is wet.
		 */
		@Sampling(every = "1s")
		@BinarySensor(name = "Flood")
		State<Boolean> flood = Source.of(Probe::isWet);
	}

	/**
	 * Device that has no sampling entity of its own, only the one of {@link Room}.
	 */
	@HaDevice(
		id = "cellar",
		name = "Cellar")
	static class Cellar extends Room {}

	/**
	 * Flood probe.
	 */
	@Singleton
	static class Probe {

		/**
		 * Checks whether the probe is wet.
		 *
		 * @return Always false, the floor is dry
		 */
		boolean isWet() {
			return false;
		}
	}

	@Test
	void test_registersDeviceClassForReflection() {
		// The build step below did the check, so the started application is the proof.
	}

	private static void addCheck(final BuildChainBuilder chain) {
		chain
			.addBuildStep(SamplingDeviceReflectionTest::check)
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
			Room.class.getName(),
			Cellar.class.getName());

		context.produce(new FeatureBuildItem(FEATURE));
	}
}
