# Example 2: Garden lamp

Package `com.github.sarxos.ha.examples.lamp`.

A lamp that Home Assistant switches on and off, and that can switch itself off after a number of
minutes set in Home Assistant. The first example only sent values to Home Assistant. This one also
receives them.

## What you will learn

- how `@Switch` and `@Numeric` entities receive commands from Home Assistant,
- what the framework checks before a command changes a field,
- how to react to a change with an observer, whoever caused it,
- how to keep hardware behind an interface, with a simulated default,
- how `State.age()` replaces a timer.

## The device

[`GardenLamp`](../src/main/java/com/github/sarxos/ha/examples/lamp/GardenLamp.java):

```java
@Switch(name = "Lamp")
State<Boolean> lamp;

@Numeric(
	name = "Auto off",
	unit = "min",
	min = 0,
	max = 240,
	step = 5,
	initial = 0,
	mode = SLIDER)
State<Integer> autoOff;
```

- `@Switch` is an ON/OFF entity that Home Assistant can change. It shows a toggle and sends `ON` or
  `OFF` to `home/garden_lamp/lamp/set`. A switch starts OFF.
- `@Numeric` is a number that Home Assistant can change. `min`, `max` and `step` configure the
  editor in Home Assistant, and the framework enforces `min` and `max` on every command. `initial`
  is the value at the first start; later the value set in Home Assistant is restored from the
  broker. `mode = SLIDER` shows a slider instead of an input box.
- The value type `Integer` makes the framework accept `30` and also `30.0`, which is what Home
  Assistant sends for numbers, and reject `12.5`.

## A command, step by step

The user flips the lamp toggle in Home Assistant:

1. Home Assistant publishes `ON` to `home/garden_lamp/lamp/set`.
2. The MQTT transport receives it and asks the registry to apply `ON` to `garden_lamp.lamp`.
3. The registry finds the entity, checks it is writable, and parses `ON` to `Boolean.TRUE`. A
   malformed value such as `MAYBE` is rejected here.
4. For numbers, the registry checks the range. `auto_off = 300` is rejected here, because the
   maximum is 240.
5. The registry validates the whole device with Bean Validation. This device has no constraints,
   so it passes. Example 3 shows a constraint that fails.
6. The value changes and a `Changed` event is fired, with the source `mqtt`.
7. `LampController.onLamp` receives it and closes the relay.
8. The MQTT transport publishes `ON` to `home/garden_lamp/lamp/state`, and the Home Assistant
   toggle settles on ON.

When any check fails, the value stays as it was, the current state is published again so the Home
Assistant toggle jumps back, and the reason is logged.

## Reacting to changes

[`LampController`](../src/main/java/com/github/sarxos/ha/examples/lamp/LampController.java):

```java
void onLamp(@Observes @Entity("lamp") final Changed<Boolean> change) {

	Log.infof("Lamp %s -> %s, requested by %s", change.oldValue(), change.newValue(), change.source());

	final var lit = change.newValue();

	if (lit) {
		relay.close();
	} else {
		relay.open();
	}
}
```

`@Entity("lamp")` selects the changes of the `lamp` entity. The observer runs for every effective
change, whoever caused it: Home Assistant, the web UI, a test, or the application itself. That is
the important design decision of this example: **the hardware follows the entity**. There is one
place that moves the relay, so the relay can never disagree with what Home Assistant shows.

Compare it with the opposite approach, where the MQTT command handler moves the relay and the timer
moves the relay and sets the entity. Each new way of switching the lamp would need to remember to do
both, and one day one of them would forget.

## Hardware behind an interface

[`Relay`](../src/main/java/com/github/sarxos/ha/examples/lamp/Relay.java) has two methods,
`close()` and `open()`.
[`SimulatedRelay`](../src/main/java/com/github/sarxos/ha/examples/lamp/SimulatedRelay.java) only
remembers its position and logs it:

```java
@Singleton
@Reserve
@Priority(0)
public class SimulatedRelay implements Relay { ... }
```

`@Reserve` is a CDI 5 feature: a reserve bean is used only when there is no other bean of the same
type. Add a `GpioRelay implements Relay` bean to the application and it replaces the simulated one
without touching anything else. The `@Priority` is required: a reserve bean without it is not
registered at all.

The simulation lets the example run on any computer, and lets tests check what the hardware did.

## A timer without a timer

The lamp switches itself off after `auto_off` minutes:

```java
void onTick(@Observes final Tick tick) {
	if (isLitTooLong()) {
		device.turnOff();
	}
}

private boolean isLitTooLong() {

	final var lit = device.lamp.get();

	if (!lit) {
		return false;
	}

	final var minutes = device.autoOff.get();

	if (minutes == 0) {
		return false;
	}

	final var limit = Duration.ofMinutes(minutes);
	final var litFor = device.lamp.age();

	return litFor.compareTo(limit) >= 0;
}
```

`lamp.age()` is the time since the lamp last changed its value. While the lamp is ON, that is how
long it has been lit. There is no timer to start, cancel or restart: when the user switches the
lamp off and on again, the age starts from zero on its own.

`device.turnOff()` is a small method on the device that sets the lamp entity to OFF. Operations
like this one belong on the device, next to the entities they change, so controllers read like a
description of what happens. The change is internal, and it fires `Changed` like any other change,
so `onLamp` opens the relay and the MQTT transport publishes `OFF`. Nothing else needs to be done.

## The test

[`GardenLampTest`](../src/test/java/com/github/sarxos/ha/examples/lamp/GardenLampTest.java):

```java
@Test
void switchesOffAfterAutoOffTime() {

	probe
		.accept("auto_off", "5")
		.accept("lamp", "ON")
		.advance(ofMinutes(5).minus(ofSeconds(1)))
		.expect("lamp", true)
		.advance(ofSeconds(1))
		.expect("lamp", false);

	assertFalse(relay.isClosed());
}
```

`accept` sends the command as text, exactly as Home Assistant does, so the test goes through parsing,
range checks and validation. Five minutes of lamp life take a few milliseconds. The last line
checks the hardware: the relay followed the entity.

`rejectsAutoOffOutsideRange` checks the other side: `300`, `-5` and `MAYBE` are rejected and the
values stay unchanged.

## Try it

With the application running:

```bash
mosquitto_pub -t home/garden_lamp/auto_off/set -m 5
```

```bash
mosquitto_pub -t home/garden_lamp/lamp/set -m ON
```

The log shows the relay closing, and five minutes later opening again.

```bash
mosquitto_pub -t home/garden_lamp/auto_off/set -m 500
```

The log shows the command rejected as out of range, and the state topic still says `5`.

Next: [Example 3, Thermostat](03-thermostat.md).
