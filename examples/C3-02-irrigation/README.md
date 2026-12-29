# C3-02 Irrigation

In this example we water the lawn and the vegetables from one pipe. The pressure is enough for one
of them only, so the two valves must never be open at the same time. A forgotten valve has to close
by itself.

![Irrigation in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to hide hardware behind an interface, and how to measure time with `Tick` and `age()`. This is
  explained in [C2-03-garden-lamp](../C2-03-garden-lamp).
* How to write a rule with `@AssertTrue`. This is explained in
  [C3-01-leak-guard](../C3-01-leak-guard).

What we will learn:

* How to write a rule that joins two switches.
* How to set a time limit that nobody can turn off.
* How to control a few pieces of hardware without repeating the code.
* How to test the reason of a refusal, and how to test a long time without waiting.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C3-02-irrigation/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/> and turn on the **Lawn**.

![The panel with the lawn turned on](src/etc/resources/panel.png)

Now let us try to turn on the **Vegetables** too. The command is refused, and the panel explains
why.

![The refused command](src/etc/resources/panel-rejected.png)

When we turn off the lawn, the vegetables can be watered.

## Step 2 - Describing the Device

The device is described by the class
[Irrigation.java](src/main/java/com/github/sarxos/ha/examples/irrigation/Irrigation.java). It has
one switch for each valve, and this is the first of them.

```java
@Transient(why = "Water must not start to flow by itself after a power failure")
@Switch(
  name = "Lawn",
  icon = "mdi:sprinkler-variant")
State<Boolean> lawn;
```

The third entity is the time after which an open valve closes.

```java
@Numeric(
  name = "Watering time",
  unit = "min",
  min = 1,
  max = 60,
  initial = 15,
  mode = SLIDER,
  icon = "mdi:timer-outline")
State<Integer> wateringTime;
```

In the garden lamp, 0 meant that the lamp never turns itself off. Here the smallest value is 1. A
forgotten lamp only uses some electricity, but a forgotten valve floods the garden, and thus the
limit can be changed, but it cannot be turned off.

## Step 3 - Joining Two Switches with a Rule

The rule looks at both valves.

```java
@AssertTrue(
  message = """
    Only one zone can be watered at a time. \
    Turn the other zone off first.""")
boolean isOneZoneAtMost() {
  final var isLawnOpen = lawn.get();
  final var isVegetablesOpen = vegetables.get();
  return !(isLawnOpen && isVegetablesOpen);
}
```

It returns `false` in one case only, when both valves are open. The rule does not say which valve
is more important. The one that was opened first stays open, and the command for the other one is
refused.

We could close the first valve automatically instead of refusing. However, somebody who waters the
lawn would not know why the water has stopped. A refusal with a reason is easier to understand.

## Step 4 - Moving the Valves

The hardware is described by the interface
[Valves.java](src/main/java/com/github/sarxos/ha/examples/irrigation/Valves.java).

```java
public interface Valves {

  void open(Zone zone);

  void close(Zone zone);
}
```

`Zone` is an enum with two values, `LAWN` and `VEGETABLES`. Thanks to it, one interface is enough
for any number of valves. The simulator,
[ValvesSim.java](src/main/java/com/github/sarxos/ha/examples/irrigation/ValvesSim.java), remembers
which zones are open and writes to the log.

The valves are moved by the class
[IrrigationController.java](src/main/java/com/github/sarxos/ha/examples/irrigation/IrrigationController.java).
Each switch has its own observer.

```java
void onLawn(@Observes @Entity(LAWN) final Changed<Boolean> change) {
  move(Zone.LAWN, change);
}

void onVegetables(@Observes @Entity(VEGETABLES) final Changed<Boolean> change) {
  move(Zone.VEGETABLES, change);
}
```

The observers only say which zone has changed. The rest is the same for both, and therefore it is in
one method.

```java
private void move(final Zone zone, final Changed<Boolean> change) {

  final var isOpen = change.newValue();

  if (isOpen) {
    valves.open(zone);
  } else {
    valves.close(zone);
  }
}
```

There is no check here whether the other valve is open. A refused command does not change the
entity, so there is no `Changed` event, and the valve does not move.

## Step 5 - Closing a Forgotten Valve

The time is checked every second, separately for each valve.

```java
void onTick(@Observes final Tick tick) {

  if (isWateredEnough(device.lawn)) {
    device.stopLawn();
  }

  if (isWateredEnough(device.vegetables)) {
    device.stopVegetables();
  }
}
```

The `isWateredEnough()` method takes an entity as its argument. `State` is an ordinary object, and
thus it can be passed to a method like any other.

```java
private boolean isWateredEnough(final State<Boolean> valve) {

  final var isOpen = valve.get();

  if (!isOpen) {
    return false;
  }

  final var minutes = device.wateringTime.get();
  final var limit = Duration.ofMinutes(minutes);
  final var openFor = valve.age();

  return openFor.compareTo(limit) >= 0;
}
```

A closed valve needs nothing. For an open one, we compare the time since it was opened with the
limit. When the time is up, the controller turns off the switch, and the observer from the previous
step closes the valve.

To see it, we set the **Watering time** to 1, turn on the lawn and wait a minute.

## Step 6 - Testing the Rule and the Time

The tests are in
[IrrigationTest.java](src/test/java/com/github/sarxos/ha/examples/irrigation/IrrigationTest.java).
Besides the device, they use the simulator, and thus they can check what the valves really did.

```java
@Inject
DeviceProbe<Irrigation> probe;

@Inject
ValvesSim valves;
```

In the previous example, `reject()` checked that a command was refused. Here we also want to know
the reason, so we use `command()`, which returns the result.

```java
probe.accept(LAWN, "ON");

final var result = probe.command(VEGETABLES, "ON");

assertThat(result).isInstanceOfSatisfying(Rejected.class, rejected -> assertThat(rejected.reason())
  .contains("Only one zone can be watered at a time"));
```

The result is `Rejected`, and its `reason()` is the text from the rule. The same test checks at the
end that only the valve of the lawn is open.

Another test checks the time limit, one second before the end and at the end.

```java
probe
  .accept(VEGETABLES, "ON")
  .advance(ofMinutes(15).minus(ofSeconds(1)))
  .expect(VEGETABLES, true)
  .advance(ofSeconds(1))
  .expect(VEGETABLES, false);
```

The `advance()` method moves the clock of the application, so we do not have to wait 15 minutes.

We run the tests with the following command.

```bash
mvn -f examples/C3-02-irrigation/pom.xml test
```

## Step 7 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C3-02-irrigation/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C3-02-irrigation/target/quarkus-app/quarkus-run.jar
```

**Irrigation** is visible under **Settings > Devices & services > MQTT**. When we turn on both
switches there, the second one goes back to OFF, and the attributes of the **Rejected command**
entity contain the reason.

## Exercise

Add a third zone called **Flowers**. It needs a new value in `Zone`, a switch, an observer and a
check of the time. The rule has to allow one open valve out of three. It is easier to count the
open valves than to compare each pair.

> **The order of saving**
>
> The `FLOWERS` constant is generated from the device class. In dev mode, save `Zone` and
> `Irrigation` first, and refresh the panel. Then change the controller. When all the files are
> saved at once, the controller does not see the new constant, and the page shows a compilation
> error.

## Summary

We have built a device with two valves that never open together. The rule protects the pressure,
the controller moves the valves, and the time limit closes the one that was forgotten. Each of
these things is in one place, and thus it is easy to find and to change.

In the next example, [C3-03-freezer-alarm](../C3-03-freezer-alarm), we will build an alarm that also
notices when its own sensor is broken.
