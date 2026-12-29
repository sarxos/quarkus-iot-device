package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.MOISTURE;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.DeviceModel;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Sampling entities - entity fields whose initial value is {@code Source.of(...)}. The framework
 * replaces the sample with the entity state at start and samples the source bean every period.
 */
class SamplingEntityTest {

	private static final EntityAddress LEAK = new EntityAddress("tank", "leak");

	private static final EntityAddress LEVEL = new EntityAddress("tank", "level");

	private static final EntityAddress FLOOD = new EntityAddress("cellar", "flood");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Tank.class,
			Room.class,
			Cellar.class,
			Attic.class,
			Probe.class,
			ProbeSim.class,
			Gauge.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	@Inject
	DeviceModel model;

	@Inject
	Ticker ticker;

	@Inject
	Tank tank;

	@Inject
	Cellar cellar;

	@Inject
	Attic attic;

	@Inject
	ProbeSim probe;

	@Inject
	Gauge gauge;

	@Test
	void test_describesSamplingEntities() {

		final var leak = model.entity(LEAK);
		final var level = model.entity(LEVEL);

		assertThat(leak.every()).isEqualTo(Duration.ofSeconds(2));
		assertThat(leak.valueType()).isEqualTo(Boolean.class);
		assertThat(level.every()).isEqualTo(Duration.ofSeconds(1));
		assertThat(level.valueType()).isEqualTo(Double.class);
	}

	@Test
	void test_replacesSampleWithEntityState() {
		assertThat(tank.leak).isInstanceOf(EntityState.class);
		assertThat(tank.level).isInstanceOf(EntityState.class);
	}

	@Test
	void test_samplesSourceBeanOnFirstTickAndThenEveryPeriod() {

		// The only test that fires ticks. The probe and the tick numbers are shared by all tests,
		// so a second such test would depend on the order of the tests.

		// The device reads its own field, like a rule or an observer does. The value is the last
		// sample, not a new reading of the probe. There is no sample before the first tick.

		probe.wet = true;
		gauge.distance = 30;

		assertThat(tank.leak.get()).isNull();
		assertThat(tank.level.get()).isNull();

		ticker.fire();

		assertThat(tank.isLeaking()).isTrue();
		assertThat(tank.level.get()).isEqualTo(70.0);
		assertThat(cellar.flood.get()).isTrue();
		assertThat(attic.flood.get()).isTrue();

		// Ticks come every second, so a period of 2s means ticks 2, 4, 6 and so on.

		ticker.fire();

		probe.wet = false;
		gauge.distance = 40;

		// Tick 3 samples only the level. The leak keeps the sample of tick 2.

		ticker.fire();

		assertThat(tank.isLeaking()).isTrue();
		assertThat(tank.level.get()).isEqualTo(60.0);

		ticker.fire();

		assertThat(tank.isLeaking()).isFalse();
	}

	@Test
	void test_samplesEntityDeclaredInSuperclass() {

		// The initializer of a superclass field is in the constructor of the superclass, so the
		// build reads that class, and the framework writes the field declared there. Two devices
		// extend the class, and each one gets its own entity state. The sampling
		// of the field is checked in the test that fires ticks.

		assertThat(model.entity(FLOOD).every()).isEqualTo(Duration.ofSeconds(1));
		assertThat(cellar.flood).isInstanceOf(EntityState.class);
		assertThat(attic.flood).isInstanceOf(EntityState.class);
		assertThat(attic.flood).isNotSameAs(cellar.flood);
	}

	@HaDevice(
		id = "tank",
		name = "Tank")
	static class Tank {

		static final double HEIGHT = 100;

		@Sampling(every = "2s")
		@BinarySensor(
			name = "Leak",
			deviceClass = MOISTURE)
		State<Boolean> leak = Source.of(Probe::isWet);

		@Sampling(every = "1s")
		@Sensor(
			name = "Level",
			unit = "cm")
		State<Double> level = Source.of((Gauge g) -> HEIGHT - g.distance);

		boolean isLeaking() {
			return leak.get();
		}
	}

	/**
	 * A room with a flood probe. It is not a device, the devices extend it.
	 */
	abstract static class Room {

		@Sampling(every = "1s")
		@BinarySensor(
			name = "Flood",
			deviceClass = MOISTURE)
		State<Boolean> flood = Source.of(Probe::isWet);
	}

	@HaDevice(
		id = "cellar",
		name = "Cellar")
	static class Cellar extends Room {}

	/**
	 * Second device with the field of {@link Room}. The build sees the same field once per device.
	 */
	@HaDevice(
		id = "attic",
		name = "Attic")
	static class Attic extends Room {}

	interface Probe {

		boolean isWet();
	}

	@Singleton
	static class ProbeSim implements Probe {

		volatile boolean wet;

		@Override
		public boolean isWet() {
			return wet;
		}
	}

	@Singleton
	static class Gauge {

		volatile double distance;
	}
}
