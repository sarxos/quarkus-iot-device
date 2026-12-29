package com.github.sarxos.ha.examples.tankpump;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.PROBLEM;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.LEVEL;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.LOWER_LEVEL;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.MAX_PUMP_TIME;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.UPPER_LEVEL;

import java.time.Duration;
import java.time.Instant;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;

import jakarta.validation.constraints.AssertTrue;


/**
 * A pump that empties a tank, the device for which the reducer was made.
 * <p>
 * The device has a state with history: since when the pump runs. This history lives in the
 * {@link Pump} state, and the {@link Reducer} decides the next state from the current one, the
 * water level, the settings and the time. The device has no controller. The framework runs the
 * reducer after each change of an input and on each tick, and sets the {@link When} entities from
 * the state.
 * <p>
 * A human can switch the pump from Home Assistant. A command on a {@link When} entity changes the
 * state of the reducer, but the logic wins over the human: the framework first tries the command
 * on the reducer, and refuses it when the logic would change the state at once. Starting the pump
 * in an empty tank is refused, because the pump would run dry. Stopping it in a full tank is
 * refused, because the tank would overflow. Between the two levels both commands pass.
 * <p>
 * The {@code pump_state} entity shows the state in Home Assistant, for example {@code Tripped} with
 * the time of the failure. The broker keeps it, so after a restart of the application a tripped
 * pump is still tripped.
 * <p>
 * The motor is an effect. It follows the {@code pump} entity in {@link PumpDriver}.
 *
 * @see Pump
 * @see PumpDriver
 */
@HaDevice(
	id = "tank_pump",
	name = "Tank Pump",
	manufacturer = "Megazord Corp.",
	model = "EX-006-TP")
public class TankPump {

	/**
	 * The water level in the tank. The framework reads the {@link LevelSensor} every five seconds.
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "Water level",
		unit = "cm",
		stateClass = MEASUREMENT)
	State<Double> level = Source.of(LevelSensor::level);

	/**
	 * The level at which the pump starts.
	 */
	@Numeric(
		name = "Upper level",
		unit = "cm",
		min = 0,
		max = 200,
		initial = 80)
	State<Double> upperLevel;

	/**
	 * The level at which the pump stops.
	 */
	@Numeric(
		name = "Lower level",
		unit = "cm",
		min = 0,
		max = 200,
		initial = 20)
	State<Double> lowerLevel;

	/**
	 * The longest run of the pump, in minutes. A longer run means that the pump is broken.
	 */
	@Numeric(
		name = "Max pump time",
		unit = "min",
		min = 1,
		max = 60,
		initial = 10)
	State<Integer> maxPumpTime;

	/**
	 * Whether the pump runs. Home Assistant can switch it, and the reducer decides whether the
	 * command stays.
	 */
	@Switch(name = "Pump")
	@When(Pump.Running.class)
	State<Boolean> pump;

	/**
	 * Whether the pump tripped. Read-only for Home Assistant.
	 */
	@BinarySensor(
		name = "Pump failure",
		deviceClass = PROBLEM)
	@When(Pump.Tripped.class)
	State<Boolean> pumpTripped;

	/**
	 * Decides the next state of the pump. All inputs are primitive, so the framework waits with
	 * the first step until the sensor gives the first level.
	 *
	 * @param pump the current state of the pump
	 * @param level the water level, in centimeters
	 * @param upper the level at which the pump starts
	 * @param lower the level at which the pump stops
	 * @param maxPumpTime the longest run of the pump, in minutes
	 * @param now the time of the step
	 * @return The next state of the pump
	 */
	@Reducer(
		name = "Pump state",
		initial = Pump.Off.class)
	Pump pumpState(
			final Pump pump,
			@Entity(LEVEL) final double level,
			@Entity(UPPER_LEVEL) final double upper,
			@Entity(LOWER_LEVEL) final double lower,
			@Entity(MAX_PUMP_TIME) final int maxPumpTime,
			final Instant now) {

		final var maxRuntime = Duration.ofMinutes(maxPumpTime);

		return pump.next(level, upper, lower, maxRuntime, now);
	}

	/**
	 * Checks that the lower level is below the upper one. Otherwise the pump would start and stop
	 * at once. Package private, because Quarkus rejects constraints on private getters.
	 *
	 * @return True when lower is below upper
	 */
	@AssertTrue(
		message = """
			Lower level must be below upper level. \
			Set lower below upper, or raise upper first.""")
	boolean isLowerBelowUpper() {

		final var lower = lowerLevel.get();
		final var upper = upperLevel.get();

		return lower < upper;
	}
}
