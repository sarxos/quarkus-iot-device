# Example 3: Thermostat

Package `com.github.sarxos.ha.examples.thermostat`.

A room thermostat with a comfort and an eco set point, a hysteresis, and an eco mode switch, all
adjustable from Home Assistant. It decides whether the heater runs.

## What you will learn

- how all four entity kinds work together in one device,
- how to keep the decision in a pure function that tests need no framework for,
- how a controller reacts only to changes, without any timer,
- how to tell this device's changes from those of other devices,
- how a Bean Validation constraint protects a rule that spans several entities.

## The device

[`Thermostat`](../src/main/java/com/github/sarxos/ha/examples/thermostat/Thermostat.java) has six
entities:

| Entity | Kind | Written by | Meaning |
|--------|------|------------|---------|
| `temperature` | `@Sensor` | the framework, from the thermometer | measured room temperature |
| `comfort_temperature` | `@Numeric` | Home Assistant | set point when eco mode is off |
| `eco_temperature` | `@Numeric` | Home Assistant | set point when eco mode is on |
| `hysteresis` | `@Numeric` | Home Assistant | allowed drift from the set point |
| `eco_mode` | `@Switch` | Home Assistant | which set point to use |
| `heating` | `@BinarySensor` | the application | whether the heater runs |

`heating` is a binary sensor, not a switch, on purpose. The thermostat decides it, so Home
Assistant must not change it. Home Assistant shows it as "Running" or "Not running", and a command
sent to it is rejected as read-only.

The device identifier is a constant, because the controller needs it too:

```java
@HaDevice(
	id = Thermostat.ID,
	...)
public class Thermostat {

	public static final String ID = "thermostat";
```

## The decision as a pure function

[`Climate`](../src/main/java/com/github/sarxos/ha/examples/thermostat/Climate.java) is a record
with the three values the decision needs, and one method:

```java
public record Climate(double temperature, double setpoint, double hysteresis) {

	public boolean heating(final boolean heating) {

		if (isTooCold()) {
			return true;
		}
		if (isTooWarm()) {
			return false;
		}

		return heating;
	}

	private boolean isTooCold() {
		return temperature <= setpoint - hysteresis;
	}

	private boolean isTooWarm() {
		return temperature >= setpoint + hysteresis;
	}
}
```

With a set point of 21 degrees and a hysteresis of 0.5 degrees, the heater starts at 20.5 degrees and stops at
21.5 degrees. Between them, in the dead band, it keeps doing what it does. Without the dead band a
temperature hovering around 21 degrees would switch the heater on and off every few seconds.

The record knows nothing about Quarkus, entities or time.
[`ClimateTest`](../src/test/java/com/github/sarxos/ha/examples/thermostat/ClimateTest.java) checks
every case in a table and runs in a millisecond. Keep decisions like this one out of the
controller whenever you can: they are the part most worth testing, and the easiest to test.

## The controller

[`ThermostatController`](../src/main/java/com/github/sarxos/ha/examples/thermostat/ThermostatController.java)
connects the function to the device:

```java
void onChanged(@Observes final Changed<?> change) {
	if (isInput(change)) {
		regulate();
	}
}

private static boolean isInput(final Changed<?> change) {

	if (!Thermostat.ID.equals(change.device())) {
		return false;
	}

	return !OUTPUT.equals(change.entity());
}
```

The observer has no `@Entity` qualifier, so it receives the changes of all entities of all devices
in the application, including the lamp and the leak guard. `isInput` keeps only the changes of this
thermostat, and skips `heating`, which the controller writes itself.

Every input change re-runs the decision:

```java
private void regulate() {

	final var temperature = device.temperature.get();

	if (temperature == null) {
		return;
	}

	final var setpoint = setpoint();
	final var hysteresis = device.hysteresis.get();
	final var climate = new Climate(temperature, setpoint, hysteresis);
	final var heating = climate.heating(device.heating.get());

	device.heating.set(heating);
}
```

There is no tick here. A new reading, a new set point from Home Assistant, or the eco mode switch
are all changes, and each one triggers a decision at once. When the user lowers the set point in
Home Assistant, the heater stops in the same moment, not at the next sampling.

The temperature is `null` until the first reading. A sensor without an initial value is unknown,
and the controller waits instead of guessing.

## The thermometer

`temperature` is a sampling entity, like the leak sensor of example 4. Its declaration says where
the values come from:

```java
@Sensor(
	name = "Temperature",
	unit = "°C",
	deviceClass = TEMPERATURE,
	stateClass = MEASUREMENT,
	every = "1s")
State<Double> temperature = Sample.of(Thermometer::read);
```

Every second the framework takes the `Thermometer` bean from CDI, calls `read()` and sets the
result. The default
[`ThermometerSim`](../src/main/java/com/github/sarxos/ha/examples/thermostat/ThermometerSim.java)
is a reserve bean, like the relay in example 2: a room that cools down towards 10 degrees and warms
up while `heating` is ON. Run the application and watch the temperature settle between 20.5 degrees
and 21.5 degrees. A real thermometer with a higher priority replaces the simulator without a change
in the device.

## A rule across entities

Eco must be colder than comfort. A range on one number cannot say that, because the limit depends
on the other number. The rule is a constraint on the device instead:

```java
@AssertTrue(
	message = """
		Eco temperature must be lower than comfort temperature. \
		Set eco temperature below comfort temperature or raise comfort temperature first.""")
boolean isEcoBelowComfort() {

	final var eco = ecoTemperature.get();
	final var comfort = comfortTemperature.get();

	return eco < comfort;
}
```

Every command to the device is applied tentatively and then the whole device is validated. When a
constraint fails, the value is rolled back, the command is rejected with this message, and Home
Assistant gets the old value back. The same check runs at start, so a configuration with eco above
comfort stops the application with this sentence in the log.

The method is package private, not private, because Quarkus rejects constraints on private
getters. Write the message as a full sentence that names the setting and says what to do: it is
what a user sees in the log. The backslash at the end of a text block line joins it with the next
one, so the message is a single line.

## The test

[`ThermostatTest`](../src/test/java/com/github/sarxos/ha/examples/thermostat/ThermostatTest.java)
holds the temperature sensor at chosen values. `hold` overrides what the framework samples, so the
simulated room does not interfere:

```java
@Test
void test_ecoModeSwitchesToEcoSetpoint() {
	probe
		.hold(TEMPERATURE, 20.0)
		.expect(HEATING, true)
		.accept(ECO_MODE, "ON")
		.expect(HEATING, false)
		.hold(TEMPERATURE, 16.5)
		.expect(HEATING, true);
}
```

No `tick()` or `advance()` here: the controller reacts to changes, so the result is visible right
after each step. `test_rejectsEcoNotBelowComfort` checks the constraint, and
`test_rejectsCommandsToHeatingIndicator` checks that Home Assistant cannot switch the heater.

All test classes of the module share one running application, so `@AfterEach` releases the held
sensor, and `@BeforeEach` sets every value the test relies on.

## Try it

```bash
mosquitto_pub -t home/thermostat/eco_temperature/set -m 25
```

The log shows the command rejected with the sentence from `@AssertTrue`.

```bash
mosquitto_pub -t home/thermostat/eco_mode/set -m ON
```

The heater stops, and the simulated room slowly cools towards 17 degrees.

Next: [Example 4, Leak guard](04-leak-guard.md).
