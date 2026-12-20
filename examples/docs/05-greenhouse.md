# Example 5: Greenhouse

Package `com.github.sarxos.ha.examples.greenhouse`.

A greenhouse with a thermometer and a fan. The fan runs while the air is hotter than a maximum set
in Home Assistant. The air temperature is not a field: it is a method, and the framework calls it
on its own.

## What you will learn

- how a sensor becomes a method instead of a field,
- how often the framework calls the method, and when it calls it first,
- that a sensor method fires changes like any other entity,
- that a device class may hold its own logic,
- when to use a method and when a field.

## The device

[`Greenhouse`](../src/main/java/com/github/sarxos/ha/examples/greenhouse/Greenhouse.java)
has two fields and one sensor method:

```java
@HaDevice(id = "greenhouse", name = "Greenhouse")
public class Greenhouse {

	@Inject
	AirThermometer thermometer;

	@Switch(name = "Fan")
	State<Boolean> fan;

	@Numeric(name = "Max temperature", unit = "°C", min = 15, max = 40, step = 0.5, initial = 28)
	State<Double> maxTemperature;

	@Sensor(
		name = "Air temperature",
		unit = "°C",
		deviceClass = TEMPERATURE,
		stateClass = MEASUREMENT,
		every = "30s")
	double airTemperature() {
		return thermometer.read();
	}
}
```

Compare it with the thermostat of example 3. There, the field declares its source,
`State<Double> temperature = Sample.of(Thermometer::read)`, and the framework sets it every period.
Here a method does the same work, a sampling sensor method:

- `@Sensor` on a method makes the method an entity, a sampling sensor. The method name gives the
  identifier, so `airTemperature()` becomes `air_temperature`.
- The return type gives the value type. A primitive type is boxed, so `double` becomes `Double`.
- `every` says how often the framework calls the method. The format is the same as in
  `@Scheduled(every = ...)`, for example `30s`, `5m` or `PT1H`. The framework calls the method on
  the first tick after start, so Home Assistant does not wait a full period for the first value,
  and then once per period.
- The method must have no parameters and must not be private. It may throw. A failed call keeps the
  last value and logs a warning.

Mistakes stop the build with a sentence saying what to change. For example, a sensor method
without `every`, a method with parameters, or a method that returns `void`.

## The fan

The device class also runs the fan. It observes its own sensor:

```java
void onAirTemperature(@Observes @Entity(AIR_TEMPERATURE) final Changed<Double> change) {

	final var temperature = change.newValue();

	if (temperature == null) {
		return;
	}

	final var max = maxTemperature.get();
	final var hot = temperature > max;

	fan.set(hot);
}
```

A sensor has no value until the first reading, so the observer skips `null`. Nothing else here
knows that the temperature comes from a method. When the framework calls the method and the value
differs from the last one, it fires `Changed`, exactly as for a field. Home Assistant receives the
new value the same way too.

A new maximum set in Home Assistant takes effect with the next reading, at most 30 seconds later.

The logic is a few lines, so it stays next to the entities it uses. Examples 2 to 4 keep their
logic in a separate controller, for the reasons given in the README, under "Device and logic".

## The thermometer

[`AirThermometer`](../src/main/java/com/github/sarxos/ha/examples/greenhouse/AirThermometer.java)
is the hardware interface, as in example 2.
[`AirThermometerSim`](../src/main/java/com/github/sarxos/ha/examples/greenhouse/AirThermometerSim.java)
is a reserve bean that replays a sunny day in fast motion: the air goes from 18 to 34 degrees and
back once per hour. It reads time from `TimeService`, so tests control it.

## Method or field

| Use | When the value | Example |
|-----|----------------|---------|
| a sensor method with `every` | can be read at any moment | temperature, signal strength, free memory |
| a `State<T>` field | comes with an event, or the device logic decides it | leak from an interrupt, pump tripped, a command |

A method also works in an interface. A `default` method with `@Sensor` adds the entity to every
device that implements the interface, without code in the device class. The extension has one
such mixin, `Diagnostics`, with the sensors `uptime` and `free_memory`. `apps/beczkochron` uses it.

## The test

[`GreenhouseTest`](../src/test/java/com/github/sarxos/ha/examples/greenhouse/GreenhouseTest.java)
checks the reading and the fan:

```java
@Test
void test_readsThermometerEvery30Seconds() {

	probe
		.release(AIR_TEMPERATURE)
		.advance(ofSeconds(30));

	final Double temperature = probe.get(AIR_TEMPERATURE);

	assertNotNull(temperature);
}

@Test
void test_runsFanAboveMaxTemperature() {
	probe
		.hold(AIR_TEMPERATURE, 28.5)
		.expect(FAN, true)
		.hold(AIR_TEMPERATURE, 28.0)
		.expect(FAN, false);
}
```

`advance` fires ticks, and the framework calls the method on them. `hold` works for a sensor
method too: while the value is held, the readings are kept aside, so the fan logic sees exact
temperatures.

## Try it

```bash
mosquitto_sub -v -t 'home/greenhouse/#'
```

A new air temperature arrives every 30 seconds, and the fan switches when it crosses 28 degrees.

```bash
mosquitto_pub -t home/greenhouse/max_temperature/set -m 20
```

With the next reading the fan starts, unless the simulated air is already below 20 degrees.

## Where to go next

You have seen every part of the extension that a device needs. The `apps/beczkochron` module puts
them together in a real application: a barrel level sensor, a pump with a maximum runtime, a state
machine in a pure function, a web UI, and tests that run five minutes of pumping in milliseconds.
