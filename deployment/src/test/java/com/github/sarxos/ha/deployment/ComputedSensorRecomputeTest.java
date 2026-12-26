package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A computed sensor is computed again after a change of an entity it read in its last
 * computation - once per transaction, only for the branch that ran, and only when the entity
 * value really changes.
 */
class ComputedSensorRecomputeTest {

	private static final EntityAddress VOLUME = new EntityAddress("tank", "volume");

	private static final EntityAddress BAND = new EntityAddress("tank", "band");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Tank.class, BandChanges.class));

	/**
	 * A water tank with two sources of water - the main tank and a spare tank. A level has no unit.
	 * The volume is the level multiplied by 2.5. A switch selects the tank that gives the water.
	 * The tank also counts the calls of {@link #volume()}, so the tests can see when the framework
	 * calls the method.
	 */
	@HaDevice(
		id = "tank",
		name = "Tank")
	static class Tank {

		/**
		 * The level of the main tank. Home Assistant can change it. Starts at 40.
		 */
		@Numeric(
			name = "Level Main",
			max = 200,
			initial = 40)
		State<Double> levelMain;

		/**
		 * The level of the spare tank. Home Assistant can change it. Starts at 10.
		 */
		@Numeric(
			name = "Level Spare",
			max = 200,
			initial = 10)
		State<Double> levelSpare;

		/**
		 * Selects the tank that gives the water. When on, the volume comes from the spare tank.
		 * When off, the volume comes from the main tank.
		 */
		@Switch(name = "Use spare")
		State<Boolean> useSpare;

		/**
		 * How many times the framework called {@link #volume()}. Not an entity, only a counter for
		 * the tests.
		 */
		int volumeCalls;

		/**
		 * Computes the volume of water in the selected tank. The method reads the switch first,
		 * and then only the level of the selected tank. Thus the framework records only these two
		 * entities, and a change of the other level does not call this method.
		 *
		 * @return The volume in liters
		 */
		@Computing
		@Sensor(
			name = "Volume",
			unit = "L")
		double volume() {

			volumeCalls++;

			final var level = useSpare.get() ? levelSpare : levelMain;

			return level.get() * 2.5;
		}

		/**
		 * Returns the band of the main tank level, high or low. The limit is 50. Many levels
		 * give the same band, so a change of the level does not always change the band.
		 *
		 * @return "high" when the level is 50 or more, else "low"
		 */
		@Computing
		@Sensor(name = "Band")
		String band() {
			return levelMain.get() >= 50 ? "high" : "low";
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Tank tank;

	@Inject
	BandChanges bandChanges;

	@BeforeEach
	void reset() {
		registry.transaction(() -> {
			tank.useSpare.set(false);
			tank.levelMain.set(40.0);
			tank.levelSpare.set(10.0);
		});
	}

	@Test
	void test_computesAgainAfterChangeOfReadEntity() {

		assertThat(value(VOLUME)).isEqualTo(100.0);

		tank.levelMain.set(80.0);

		assertThat(value(VOLUME)).isEqualTo(200.0);
	}

	@Test
	void test_computesOncePerTransaction() {

		final var calls = tank.volumeCalls;

		// The main level changes two times in one transaction. The volume is computed only once,
		// when the transaction ends, not after each change.

		registry.transaction(() -> {
			tank.levelMain.set(10.0);
			tank.levelMain.set(20.0);
		});

		assertThat(tank.volumeCalls).isEqualTo(calls + 1);
		assertThat(value(VOLUME)).isEqualTo(50.0);
	}

	@Test
	void test_dependsOnlyOnBranchThatRan() {

		final var calls = tank.volumeCalls;

		// The main level is read, the spare level is not. A change of the spare level does nothing.

		tank.levelSpare.set(30.0);

		assertThat(tank.volumeCalls).isEqualTo(calls);

		// The switch is read in each computation, and it selects the other branch.

		tank.useSpare.set(true);

		assertThat(tank.volumeCalls).isEqualTo(calls + 1);
		assertThat(value(VOLUME)).isEqualTo(75.0);

		// Now the spare level is read, and the main level is not.

		tank.levelMain.set(90.0);

		assertThat(tank.volumeCalls).isEqualTo(calls + 1);

		tank.levelSpare.set(4.0);

		assertThat(tank.volumeCalls).isEqualTo(calls + 2);
		assertThat(value(VOLUME)).isEqualTo(10.0);
	}

	@Test
	void test_stopsWhenValueDoesNotChange() {

		final var calls = tank.volumeCalls;

		// The same value is no change, so nothing is computed.

		tank.levelMain.set(40.0);

		assertThat(tank.volumeCalls).isEqualTo(calls);

		// The band is computed again, but it stays "low", so its observers get nothing.

		final var changes = bandChanges.count;

		tank.levelMain.set(45.0);

		assertThat(value(BAND)).isEqualTo("low");
		assertThat(bandChanges.count).isEqualTo(changes);

		tank.levelMain.set(60.0);

		assertThat(value(BAND)).isEqualTo("high");
		assertThat(bandChanges.count).isEqualTo(changes + 1);
	}

	private Object value(final EntityAddress address) {
		return registry
			.findEntity(address)
			.orElseThrow()
			.get();
	}

	/**
	 * Counts the changes of the band. The framework sends a change only when the new band is
	 * different from the old one.
	 */
	@Singleton
	static class BandChanges {

		/**
		 * How many changes of the band came.
		 */
		int count;

		void onChanged(@Observes @Entity("band") final Changed<String> change) {
			count++;
		}
	}
}
