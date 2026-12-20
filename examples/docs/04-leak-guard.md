# Example 4: Leak guard

Package `com.github.sarxos.ha.examples.leak`.

A moisture probe on the floor and a motorised valve on the water supply. When the probe gets wet,
the valve closes at once, and nobody can open it again until the floor is dry.

## What you will learn

- how to read hardware without a sampler class (sampling entity),
- how to react to a sensor immediately, not on the next tick,
- how to make a dangerous command impossible, not just unlikely,
- why a switch starts OFF after a restart, and why that matters here,
- why overrides must stay disabled when sensors protect something.

## The device

[`LeakGuard`](../src/main/java/com/github/sarxos/ha/examples/leak/LeakGuard.java):

```java
@BinarySensor(
	name = "Leak",
	deviceClass = MOISTURE,
	every = "1s")
State<Boolean> leak = Sample.of(MoistureProbe::isWet);

@Switch(name = "Water supply")
State<Boolean> waterSupply;
```

The `MOISTURE` device class makes Home Assistant show the leak sensor as "Wet" or "Dry", with a
water drop icon. The water supply is a switch: ON means the valve is open.

## Reading the probe

`leak` is a **sampling entity**. Its initial value says where the values come from, and `every`
says how often. At start the framework replaces the sample with the real entity state. Every
second it takes the `MoistureProbe` bean from CDI, calls `isWet()` and sets the result on `leak`.

`MoistureProbe::isWet` is a method reference without an object. The framework gives the object, so
CDI decides which probe it is. In this example it is
[`MoistureProbeSim`](../src/main/java/com/github/sarxos/ha/examples/leak/MoistureProbeSim.java),
which is always dry. A real probe with a higher priority, or with `@IfBuildProfile("prod")`, takes
its place without a change in the device.

The field holds the last sample, not a new reading. Rules, observers and tests all read the same
value as Home Assistant, and a rule never reads the hardware itself.

Mistakes stop the compiler or the build:

| Mistake | Found by |
|---|---|
| `Sample.of(() -> Gpio.read())`, `Sample.of(probe::isWet)` | compiler, the sampler must take the bean |
| `State<Double> leak = Sample.of(MoistureProbe::isWet)` | compiler, the types do not match |
| `Sample.of(p -> true)`, a lambda without a parameter type | build, it does not say which bean |
| `Sample.of(IS_WET)`, a function kept in a constant | build, it does not say which bean |
| no bean implements `MoistureProbe`, or two do and CDI cannot choose | build |
| `Sample.of(...)` without `every`, or `every` without `Sample.of(...)` | build |
| `Sample.of(...)` on a `@Switch` or a `@Numeric` | build, each sample would overwrite a command |

## Reacting at once

[`LeakController`](../src/main/java/com/github/sarxos/ha/examples/leak/LeakController.java) closes
the valve when the leak appears:

```java
void onLeak(@Observes @Entity(LEAK) final Changed<Boolean> change) {

	final var leaking = change.newValue();

	if (!leaking) {
		Log.info("Leak is gone, the water supply may be opened again");
		return;
	}

	Log.warn("Leak detected, closing the water supply");

	device.closeWaterSupply();
}
```

A new sample fires `Changed` synchronously. `onLeak` runs inside the sampling, so the valve is
closed before the tick ends. There is no moment in which the application knows about the leak and
the valve is still open.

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
		.hold(LEAK, true)
		.reject(WATER_SUPPLY, "ON")
		.expect(WATER_SUPPLY, false);
}

@Test
void test_waterSupplyStaysClosedUntilOpenedByPerson() {
	probe
		.hold(LEAK, true)
		.release(LEAK)
		.expect(LEAK, false)
		.expect(WATER_SUPPLY, false)
		.accept(WATER_SUPPLY, "ON")
		.expect(WATER_SUPPLY, true);
}
```

`hold` in the test kit works whatever `ha.overrides.enabled` says, so tests can simulate a leak while
the production setting stays safe.

Next: [Example 5, Greenhouse](05-greenhouse.md).
