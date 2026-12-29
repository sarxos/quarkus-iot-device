package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.function.Predicate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.jboss.shrinkwrap.api.asset.StringAsset;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.projection.EntityView;
import com.github.sarxos.ha.projection.ModelView;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * The model view describes every device and entity with its current value, for all projections.
 * It covers a switch, a number with a range, a sampling sensor method, a computed sensor and a
 * sampling sensor from a mixin.
 */
class ModelViewTest {

	private static final String CONFIG = """
		quarkus.iot-device.tick.enabled = false
		""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(Pool.class, Uptime.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	/**
	 * Mixin with a sampling sensor read every minute.
	 */
	interface Uptime {

		/**
		 * Minutes since start, a fixed value for the test.
		 *
		 * @return Uptime in minutes
		 */
		@Sampling(every = "1m")
		@Sensor(
			name = "Uptime",
			unit = "min")
		default long uptime() {
			return 5;
		}
	}

	/**
	 * Device with one entity of each kind the view must describe. The computed sensor reads the
	 * target, so it has a value right after the start.
	 */
	@HaDevice(
		id = "pool",
		name = "Pool",
		manufacturer = "DIY",
		model = "P-1")
	static class Pool implements Uptime {

		/**
		 * Pump of the pool, a switch.
		 */
		@Switch(name = "Pump")
		State<Boolean> pump;

		/**
		 * Target water temperature, a number with a range and a step.
		 */
		@Numeric(
			name = "Target",
			unit = "°C",
			min = 10,
			max = 30,
			step = 0.5,
			initial = 25)
		State<Double> target;

		/**
		 * Water temperature, read every 30 seconds.
		 *
		 * @return Temperature in degrees Celsius
		 */
		@Sampling(every = "30s")
		@Sensor(
			name = "Water",
			unit = "°C",
			deviceClass = TEMPERATURE,
			stateClass = MEASUREMENT)
		double water() {
			return 24.5;
		}

		/**
		 * Water flow, read twice a second, so its period is not a whole number of seconds.
		 *
		 * @return Flow in litres per minute
		 */
		@Sampling(every = "500ms")
		@Sensor(
			name = "Flow",
			unit = "L/min")
		double flow() {
			return 12;
		}

		/**
		 * Pulse counter, read every half of a millisecond, so its period is not a whole number of
		 * milliseconds.
		 *
		 * @return Pulses since the last read
		 */
		@Sampling(every = "PT0.0005S")
		@Sensor(name = "Pulses")
		long pulses() {
			return 3;
		}

		/**
		 * How much the target is above 20 degrees, computed from the target.
		 *
		 * @return Difference in degrees Celsius
		 */
		@Computing
		@Sensor(
			name = "Margin",
			unit = "°C")
		double margin() {
			return target.get() - 20;
		}
	}

	@Inject
	ModelView model;

	@Test
	void test_formatsPeriodBelowSecondInMilliseconds() {

		final var flow = entity("flow");

		assertThat(flow.every()).isEqualTo("500ms");
	}

	@Test
	void test_formatsPeriodBelowMillisecondInNanoseconds() {

		final var pulses = entity("pulses");

		assertThat(pulses.every()).isEqualTo("500000ns");
	}

	@Test
	void test_describesDevice() {

		final var devices = model.devices();
		final var pool = devices.get(0);

		assertThat(devices).hasSize(1);
		assertThat(pool.id()).isEqualTo("pool");
		assertThat(pool.name()).isEqualTo("Pool");
		assertThat(pool.manufacturer()).isEqualTo("DIY");
		assertThat(pool.model()).isEqualTo("P-1");
		assertThat(pool.beanClass()).isEqualTo(Pool.class.getName());
		assertThat(pool.entities())
			.extracting(EntityView::id)
			.containsExactlyInAnyOrder("pump", "target", "water", "flow", "pulses", "margin", "uptime");
	}

	@Test
	void test_describesSwitch() {

		final var pump = entity("pump");

		assertThat(pump.homeAssistantId()).isEqualTo("switch.pool_pump");
		assertThat(pump.kind()).isEqualTo("switch");
		assertThat(pump.writable()).isTrue();
		assertThat(pump.valueType()).isEqualTo("Boolean");
		assertThat(pump.every()).isNull();
		assertThat(pump.computed()).isFalse();
		assertThat(pump.overridden()).isFalse();
	}

	@Test
	void test_describesNumberWithRangeAndValue() {

		final var target = entity("target");

		assertThat(target.kind()).isEqualTo("number");
		assertThat(target.writable()).isTrue();
		assertThat(target.unit()).isEqualTo("°C");
		assertThat(target.min()).isEqualTo(10.0);
		assertThat(target.max()).isEqualTo(30.0);
		assertThat(target.step()).isEqualTo(0.5);
		assertThat(target.value()).isEqualTo(25.0);
	}

	@Test
	void test_describesSamplingSensor() {

		final var water = entity("water");

		assertThat(water.kind()).isEqualTo("sensor");
		assertThat(water.writable()).isFalse();
		assertThat(water.valueType()).isEqualTo("Double");
		assertThat(water.deviceClass()).isEqualTo("temperature");
		assertThat(water.stateClass()).isEqualTo("measurement");
		assertThat(water.every()).isEqualTo("30s");
		assertThat(water.computed()).isFalse();
		assertThat(water.min()).isNull();
	}

	@Test
	void test_describesComputedSensor() {

		final var margin = entity("margin");

		assertThat(margin.computed()).isTrue();
		assertThat(margin.every()).isNull();
		assertThat(margin.value()).isEqualTo(5.0);
	}

	@Test
	void test_describesSensorFromMixinInMinutes() {

		final var uptime = entity("uptime");

		assertThat(uptime.every()).isEqualTo("1m");
		assertThat(uptime.valueType()).isEqualTo("Long");
	}

	/**
	 * Matches the view of the entity with the given identifier.
	 *
	 * @param id the entity identifier
	 * @return Predicate true for the entity with this identifier
	 */
	private static Predicate<EntityView> withId(final String id) {
		return entity -> id.equals(entity.id());
	}

	/**
	 * Finds the view of one entity of the pool.
	 *
	 * @param id the entity identifier
	 * @return View of the entity
	 */
	private EntityView entity(final String id) {
		return model
			.devices()
			.get(0)
			.entities()
			.stream()
			.filter(withId(id))
			.findFirst()
			.orElseThrow();
	}
}
