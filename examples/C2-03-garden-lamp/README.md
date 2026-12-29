# C2-03 Garden Lamp

In this example we build a lamp for the garden. It can be turned on from Home Assistant, and when we
forget about it, it turns itself off. This is the first example that controls hardware, but no
hardware is needed to run it.

![Garden Lamp in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to react to a change of a value. This is explained in
  [C2-02-night-light](../C2-02-night-light).
* What a bean is, and how to use `@Inject`. This is explained in
  [C1-01-system-monitor](../C1-01-system-monitor).

What we will learn:

* How to control hardware, and how to work without having it.
* How to do something after a given time.
* How to declare a value that is not restored after a restart.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C2-03-garden-lamp/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>, set **Auto off** to 1 and turn on the
**Lamp**.

![The lamp in the panel](src/etc/resources/panel.png)

The following lines appear in the terminal.

```
Lamp false -> true, requested by websocket
Relay closed, lamp is lit
```

After one minute, the lamp turns itself off.

```
Lamp true -> false, requested by internal
Relay opened, lamp is dark
```

This time the source of the change is `internal`, which means that it was made by the application.

## Step 2 - Describing the Device

The device is described by the class
[GardenLamp.java](src/main/java/com/github/sarxos/ha/examples/gardenlamp/GardenLamp.java). It has
two entities. The first one is the lamp.

```java
@Transient
@Switch(name = "Lamp")
State<Boolean> lamp;
```

The new part is `@Transient`. The switches from the previous examples got their last value back
after a restart. This is right for a setting, but it can be dangerous for hardware. If there was a
power failure, the lamp could turn on in the middle of the night. The `@Transient` annotation means
that the last value is not restored, and the entity always starts from its initial value. The
initial value of a switch is OFF, and thus the lamp is not lit after a restart.

The second entity is a number called **Auto off**. It defines after how many minutes the lamp turns
itself off, and 0 means never. This is a setting, and therefore it is restored as usual.

The class also has two short methods, and this is one of them.

```java
void turnOff() {
  lamp.set(OFF);
}
```

The `set()` method changes the value of an entity from the code. Everyone is informed about it, in
the same way as when we click the switch.

## Step 3 - Describing the Hardware

A lamp is usually connected through a relay, which is a switch controlled by a computer. We describe
it with an interface,
[Relay.java](src/main/java/com/github/sarxos/ha/examples/gardenlamp/Relay.java).

```java
public interface Relay {

  void close();

  void open();
}
```

A closed relay lets the current through, so the lamp is lit. An open one turns it off.

Most of us do not have a relay connected to the computer. This is why there is a simulator,
[RelaySim.java](src/main/java/com/github/sarxos/ha/examples/gardenlamp/RelaySim.java), which only
remembers its position and writes to the log.

```java
@Singleton
@Reserve
@Priority(0)
public class RelaySim implements Relay {

  private volatile boolean closed;

  @Override
  public void close() {
    closed = true;
    Log.info("Relay closed, lamp is lit");
  }
```

The rest of the application uses the `Relay` interface, and it does not know whether the relay is
real.

> **A bean in reserve**
>
> `@Reserve` means that Quarkus uses this bean only when there is no other `Relay` in the
> application. It needs the `@Priority` annotation to work. When we get a real relay, we will write
> a class called `GpioRelay`, which implements `Relay` and has the `@Singleton` annotation. Quarkus
> will use it instead of the simulator, and we will not have to change any other class.

## Step 4 - Controlling the Lamp

The device and the hardware are connected by the class
[LampController.java](src/main/java/com/github/sarxos/ha/examples/gardenlamp/LampController.java).
Quarkus gives it both of them.

```java
@Inject
GardenLamp device;

@Inject
Relay relay;
```

A device is a bean too, and thus we can use `@Inject` to get it. The first observer moves the relay
when the lamp changes.

```java
void onLamp(@Observes @Entity(LAMP) final Changed<Boolean> change) {

  Log.infof("Lamp %s -> %s, requested by %s", change.oldValue(), change.newValue(), change.source());

  final var lit = change.newValue();

  if (lit) {
    relay.close();
  } else {
    relay.open();
  }
}
```

This is the only place where the relay is moved. It does not matter whether the change was made in
Home Assistant, in the panel or by the application. The hardware always follows the entity, and
thus Home Assistant always shows the real state of the lamp.

## Step 5 - Turning the Lamp Off

The second observer turns the lamp off when its time has passed.

```java
void onTick(@Observes final Tick tick) {
  if (isLitTooLong()) {
    device.turnOff();
  }
}
```

`Tick` is an event which the extension sends every second. We do not have to start or stop any
timer. Every second, we simply check whether the lamp has been on for too long.

The most important part of the `isLitTooLong()` method is at its end.

```java
final var limit = Duration.ofMinutes(minutes);
final var litFor = device.lamp.age();

return litFor.compareTo(limit) >= 0;
```

The `age()` method returns the time that has passed since the last change of the value. Since the
lamp is on, this is how long it has been lit. When somebody turns it off and on again, the time is
counted from the beginning.

There is no `relay.open()` here. It is enough to change the entity, because the first observer will
notice it and move the relay.

## Step 6 - Testing the Lamp

In
[GardenLampTest.java](src/test/java/com/github/sarxos/ha/examples/gardenlamp/GardenLampTest.java) we
check that the lamp turns off after 5 minutes, but not a second earlier.

```java
@Test
void test_switchesOffAfterAutoOffTime() {

  probe
    .accept(AUTO_OFF, "5")
    .accept(LAMP, "ON")
    .advance(ofMinutes(5).minus(ofSeconds(1)))
    .expect(LAMP, true)
    .advance(ofSeconds(1))
    .expect(LAMP, false);

  assertThat(relay.isClosed()).isFalse();
}
```

The last line asks the simulator about its position. This way we know that not only the entity has
changed, but the relay has moved too.

We run the tests with the following command.

```bash
mvn -f examples/C2-03-garden-lamp/pom.xml test
```

## Step 7 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C2-03-garden-lamp/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C2-03-garden-lamp/target/quarkus-app/quarkus-run.jar
```

**Garden Lamp** is visible under **Settings > Devices & services > MQTT**. The time can be set there
with a slider.

## Exercise

Add a sensor called **On for** to the `GardenLamp` class. It should show for how many seconds the
lamp has been on, and 0 when the lamp is off. The value can be read with the following expression.

```java
lamp.age().toSeconds()
```

This sensor should have the `@Sampling` annotation, and not `@Computing`. The time passes even when
no entity changes.

## Summary

We have built a device that controls hardware. The hardware is hidden behind an interface, it always
follows the entity, and the `Tick` event together with `age()` replaces a timer.

So far, everything has been done on our command. In the next example,
[C2-04-greenhouse](../C2-04-greenhouse), the device will make decisions by itself, based on what it
measures.
