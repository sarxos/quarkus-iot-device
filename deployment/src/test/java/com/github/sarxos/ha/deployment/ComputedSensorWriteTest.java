package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.ComputedSensorEvaluator;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * A computed sensor method must only read entities. When it tries to change an entity, the change
 * fails, the entity keeps its value, the sensor keeps its value, and a warning goes to the log.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ComputedSensorWriteTest {

	private static final EntityAddress STATUS = new EntityAddress("heater", "status");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class))
		.setLogRecordPredicate(record -> ComputedSensorEvaluator.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records).anySatisfy(record -> {
			assertThat(record.getLevel()).isEqualTo(Level.WARNING);
			assertThat(record.getThrown())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Entity heater.alarm cannot change");
		}));

	/**
	 * A heater with a temperature and an alarm. The status is "ok" up to 80 degrees and "hot"
	 * above. The status method also tries to turn on the alarm when it is hot. This is not
	 * permitted, because a computed sensor method must only read entities.
	 */
	@HaDevice(
		id = "heater",
		name = "Heater")
	static class Heater {

		/**
		 * The temperature. Home Assistant can change it. Starts at 20.
		 */
		@Numeric(
			name = "Temperature",
			max = 100,
			initial = 20)
		State<Double> temperature;

		/**
		 * The alarm. The status method tries to turn it on, and it must stay off.
		 */
		@Switch(name = "Alarm")
		State<Boolean> alarm;

		/**
		 * Tells if the heater is hot. Above 80 degrees the method tries to turn on the alarm, and
		 * the framework rejects this change.
		 *
		 * @return "hot" above 80 degrees, else "ok"
		 */
		@Computing
		@Sensor(name = "Status")
		String status() {

			if (temperature.get() <= 80) {
				return "ok";
			}

			alarm.set(true);

			return "hot";
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Heater heater;

	@BeforeEach
	void reset() {
		registry.transaction(() -> {
			heater.temperature.set(20.0);
			heater.alarm.set(false);
		});
	}

	@Test
	void test_rejectsChangeFromComputedSensor() {

		assertThat(value(STATUS)).isEqualTo("ok");

		// The method tries to turn on the alarm. The change fails, so the alarm stays off and the
		// status keeps its last value.

		heater.temperature.set(90.0);

		assertThat(heater.alarm.get()).isFalse();
		assertThat(value(STATUS)).isEqualTo("ok");
	}

	@Test
	void test_permitsChangeOutsideComputedSensor() {

		// The same change from other code of the device is permitted.

		heater.alarm.set(true);

		assertThat(heater.alarm.get()).isTrue();
	}

	private Object value(final EntityAddress address) {
		return registry
			.findEntity(address)
			.orElseThrow()
			.get();
	}
}
