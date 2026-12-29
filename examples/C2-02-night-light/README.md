# C2-02 Night Light

So far, our devices have only stored and displayed values. In this example we build the first
device which does something when its value changes. It is a night light, and it says good night
when we turn it on.

![Night Light in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to declare a switch. This is explained in [C0-02-hello-switch](../C0-02-hello-switch).
* What a bean is. This is explained in [C1-01-system-monitor](../C1-01-system-monitor).

What we will learn:

* What an event is, and how to observe it.
* How to choose the entity whose changes we want to see.
* Where the constants with the identifiers of entities come from.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C2-02-night-light/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/> and turn the light on and off.

![The night light in the panel](src/etc/resources/panel.png)

There is no real lamp, so the device writes to the log. After each click, a new line appears in the
terminal.

```
Good night! The light is ON, changed by websocket
Good morning! The light is OFF, changed by websocket
```

## Step 2 - Reading the Code

The whole device is one class,
[NightLight.java](src/main/java/com/github/sarxos/ha/examples/nightlight/NightLight.java). It has
one switch, which we already know how to declare.

```java
@Switch(
  name = "Light",
  icon = "mdi:lightbulb-night")
State<Boolean> light;
```

What is new is the method below it.

```java
void onLight(@Observes @Entity(LIGHT) final Changed<Boolean> change) {

  final var isLit = change.newValue();
  final var source = change.source();

  if (isLit) {
    Log.infof("Good night! The light is ON, changed by %s", source);
  } else {
    Log.infof("Good morning! The light is OFF, changed by %s", source);
  }
}
```

We never call this method. It is called for us each time the light changes. Let us look at its
parameter, because everything important is there.

* `Changed<Boolean>` is an **event**, which is an object with information that something has
  happened. The extension sends it whenever the value of an entity changes. The type in the
  brackets is the same as in `State<Boolean>`.
* `@Observes` tells Quarkus that the method waits for such events. A method like this is called an
  **observer**.
* `@Entity(LIGHT)` chooses one entity. Without it, the method would be called for every entity with
  a `Boolean` value, for example for all switches.

The event contains the new value, the old value, the time of the change and its source. We use two
of them. `newValue()` tells us whether the light is on, and `source()` tells us who changed it.

`Log` is a class provided by Quarkus, which writes to the log. The `%s` in the text is replaced with
the source.

## Step 3 - Finding Out Who Changed the Light

When we click in the panel, the source is `websocket`, since this is how the panel talks to the
application. When we use Home Assistant, it is `mqtt`.

There is one more source. Let us leave the light on, change the text `Good night!` to `Sleep well!`,
and refresh the panel. The application starts again, and the log contains the following line.

```
Sleep well! The light is ON, changed by restore
```

The device has got its last value back from the broker, and this is a change too. This is very
useful with a real lamp. After a restart, the lamp returns to the right state, and we do not have
to write any additional code.

An event is sent only when the value is really different. If the light is on and somebody turns it
on again, nothing happens.

## Step 4 - Where LIGHT Comes From

There is no `LIGHT` constant in our code, but there is an import at the beginning of the file.

```java
import static com.github.sarxos.ha.examples.nightlight.NightLightMeta.Entities.LIGHT;
```

The `NightLightMeta` class is generated when the project is compiled. The extension reads the class
of the device and creates a constant for each entity. It can be found in the `target` directory,
and it contains the following line.

```java
public static final String LIGHT = "light";
```

We could write `@Entity("light")` instead. The constant is better, because the compiler checks it.
If we rename the field to `lamp`, the `LIGHT` constant disappears and the project does not compile.
With a plain text, we would have an observer that waits for an entity which no longer exists.

> **Why events**
>
> The switch does not know who observes it, and thus we can add another observer without changing
> the device. Every bean can have one. Events are a part of CDI, the same mechanism that gives us
> beans and `@Inject`. More about them can be found in the [introduction to
> CDI](https://quarkus.io/guides/cdi#events-and-observers).

## Step 5 - Testing the Observer

The test uses exactly this feature. The class
[ChangeRecorder.java](src/test/java/com/github/sarxos/ha/examples/nightlight/ChangeRecorder.java)
is a second observer, which remembers all changes of the light.

```java
void onLight(@Observes @Entity(LIGHT) final Changed<Boolean> change) {
  values.add(change.newValue());
}
```

The test in
[NightLightTest.java](src/test/java/com/github/sarxos/ha/examples/nightlight/NightLightTest.java)
sends commands to the switch and checks what has been remembered. The `drain()` method returns the
remembered values and forgets them.

```java
@Test
void test_sameValueIsNoChange() {

  probe
    .accept(LIGHT, "ON")
    .accept(LIGHT, "ON");

  assertThat(recorder.drain()).containsExactly(true);
}
```

The light was turned on twice, but there was only one change.

We run the tests with the following command.

```bash
mvn -f examples/C2-02-night-light/pom.xml test
```

## Step 6 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C2-02-night-light/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C2-02-night-light/target/quarkus-app/quarkus-run.jar
```

**Night Light** is visible under **Settings > Devices & services > MQTT**. When we turn the light on
there, the log says that it was changed by `mqtt`.

## Exercise

Create a class called `NightCounter` with the `@Singleton` annotation. It should observe the same
event, count how many times the light has been turned on, and write this number to the log. The
`NightLight` class should stay as it is.

## Summary

We have built a device which reacts to changes. The extension sends the `Changed` event, and any
method with `@Observes` can receive it. The `@Entity` annotation chooses the entity that we are
interested in.

In the next example, [C2-03-garden-lamp](../C2-03-garden-lamp), we will use the same event to
control a real lamp.
