# Example 4: Leak guard

Package `com.github.sarxos.ha.examples.leak`.

A moisture probe on the floor and a motorised valve on the water supply. When the probe gets wet,
the valve closes at once, and nobody can open it again until the floor is dry.

## What you will learn

- how to react to a sensor immediately, not on the next tick,
- how to make a dangerous command impossible, not just unlikely,
- why a switch starts OFF after a restart, and why that matters here,
- why overrides must stay disabled when sensors protect something.

## The device

[`LeakGuard`](../src/main/java/com/github/sarxos/ha/examples/leak/LeakGuard.java):

```java
@BinarySensor(
	name = "Leak",
	deviceClass = MOISTURE)
State<Boolean> leak;

@Switch(name = "Water supply")
State<Boolean> waterSupply;
```

The `MOISTURE` device class makes Home Assistant show the leak sensor as "Wet" or "Dry", with a
water drop icon. The water supply is a switch: ON means the valve is open.

## Reacting at once

[`LeakController`](../src/main/java/com/github/sarxos/ha/examples/leak/LeakController.java) reads
the probe on every tick:

```java
void sample(@Observes final Tick tick) {

	final var wet = probe.isWet();

	device.leak.set(wet);
}
```

and closes the valve when the leak appears:

```java
void onLeak(@Observes @Entity("leak") final Changed<Boolean> change) {

	final var leaking = change.newValue();

	if (!leaking) {
		Log.info("Leak is gone, the water supply may be opened again");
		return;
	}

	Log.warn("Leak detected, closing the water supply");

	device.closeWaterSupply();
}
```

`device.leak.set(wet)` fires `Changed` synchronously. `onLeak` runs inside that call, so the valve
is closed before `set` returns. There is no moment in which the application knows about the leak
and the valve is still open.

The valve does not open again when the leak is gone. A leak usually means something broke, and a
person should look before the water flows again. Automating the way back is easy and almost always
wrong.

## Making the dangerous command impossible

Closing the valve is not enough: Home Assistant, an automation or a curious person could open it
again a second later. The device forbids that state outright:

```java
@AssertTrue(
	message = """
		Water supply must stay closed while a leak is detected. \
		Remove the water and dry the leak probe, then open the water supply again.""")
boolean isClosedDuringLeak() {

	final var leaking = leak.get();

	if (!leaking) {
		return true;
	}

	final var open = waterSupply.get();

	return !open;
}
```

Every command is validated against the whole device before it takes effect. `ON` sent to the water
supply during a leak is rejected with this message, the valve stays closed, and the Home Assistant
toggle jumps back to OFF. The rule lives on the device, so it holds for every transport, including
ones added later.

The two mechanisms complement each other. The controller puts the device into the safe state. The
constraint keeps it there.

## Restarts

A switch starts OFF, and unlike numbers, switches are not restored from the broker. After a restart
or a power cut the water stays closed until a person opens it. For a lamp that may be a nuisance;
for a valve it is the safe default. When you design a device, decide for each switch whether OFF is
the safe state, and name the switch so that it is.

## Overrides

`ha.overrides.enabled=true` lets commands hold read-only sensors at a value, which is handy for
trying the examples without hardware:

```bash
mosquitto_pub -t home/leak_guard/leak/set -m ON
```

```bash
mosquitto_pub -t home/leak_guard/leak/set -m ''
```

The first command holds the leak sensor wet, and the valve closes. The empty command releases the
sensor.

The same switch also lets anyone hold the sensor **dry** during a real leak, and open the valve.
Keep overrides disabled, which is the default, wherever a sensor protects something.

## The test

[`LeakGuardTest`](../src/test/java/com/github/sarxos/ha/examples/leak/LeakGuardTest.java):

```java
@Test
void test_refusesToOpenWaterSupplyDuringLeak() {
	probe
		.hold("leak", true)
		.reject("water_supply", "ON")
		.expect("water_supply", false);
}

@Test
void test_waterSupplyStaysClosedUntilOpenedByPerson() {
	probe
		.hold("leak", true)
		.release("leak")
		.expect("leak", false)
		.expect("water_supply", false)
		.accept("water_supply", "ON")
		.expect("water_supply", true);
}
```

`hold` in the test kit works whatever `ha.overrides.enabled` says, so tests can simulate a leak while
the production setting stays safe.

## Where to go next

You have seen every part of `ha-core` that a device needs. The `ha-beczkochron` module puts them
together in a real application: a barrel level sensor, a pump with a maximum runtime, a state
machine in a pure function, a web UI, and tests that run five minutes of pumping in milliseconds.
