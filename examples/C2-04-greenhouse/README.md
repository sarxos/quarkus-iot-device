# C2-04 Greenhouse

In this example we build a greenhouse with a fan. The device measures the air temperature, and when
it is too hot, it turns the fan on. This is the first device that makes decisions by itself.

![Greenhouse in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to react to a change of a value. This is explained in
  [C2-02-night-light](../C2-02-night-light).
* How to hide hardware behind an interface, and what `@Transient` is. This is explained in
  [C2-03-garden-lamp](../C2-03-garden-lamp).

What we will learn:

* How to react to a new reading of a sensor.
* When a device starts to work, and why it reads its sensors first.
* Why a device that makes decisions has to observe its settings too.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C2-04-greenhouse/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>.

![The greenhouse in the panel](src/etc/resources/panel.png)

There is no real thermometer, so the temperature is simulated. It goes up and down between 18 and 34
degrees, and the whole cycle takes one hour.

Let us set **Max temperature** below the current **Air temperature**. The **Fan** turns on. When we
set it above the current temperature, the fan turns off.

## Step 2 - Measuring the Temperature

The whole device is one class,
[Greenhouse.java](src/main/java/com/github/sarxos/ha/examples/greenhouse/Greenhouse.java). It gets
the thermometer with `@Inject`.

```java
@Inject
AirThermometer thermometer;
```

[AirThermometer.java](src/main/java/com/github/sarxos/ha/examples/greenhouse/AirThermometer.java)
is an interface with one method, and the simulator is in
[AirThermometerSim.java](src/main/java/com/github/sarxos/ha/examples/greenhouse/AirThermometerSim.java).
It is a bean in reserve, in the same way as the relay of the garden lamp.

The temperature is read every 30 seconds.

```java
@Sampling(every = "30s")
@Sensor(
  name = "Air temperature",
  unit = "°C",
  deviceClass = TEMPERATURE,
  stateClass = MEASUREMENT)
double airTemperature() {
  return thermometer.read();
}
```

The device does not work until all its sensors have been read. Its values from before the restart
come first, then the first readings, and only then our code is called. Thus the temperature is always
known when we need it, and there is no need to check it.

If the thermometer does not answer, the device waits and tries again every second. Until then it
refuses commands, and the log tells us which sensor it waits for.

## Step 3 - Describing the Fan

The device has two more entities. The first one is the fan.

```java
@Transient
@Switch(name = "Fan")
State<Boolean> fan;
```

It has the `@Transient` annotation, and thus its last value is not restored after a restart. The
fan always starts from its initial value, which for a switch is OFF. When the device knows the
temperature, it decides whether to turn the fan on.

The second one is **Max temperature**, a number between 15 and 40 degrees. The fan should work when
the air is warmer than that.

## Step 4 - Making a Decision

The decision is made in one method.

```java
private void controlFan() {

  final var temperature = airTemperature();
  final var max = maxTemperature.get();
  final var isHot = temperature > max;

  fan.set(isHot);
}
```

When we call `airTemperature()` in our code, it does not read the thermometer. It returns the result
of the last reading, and thus we can call it as often as we like.

We compare the temperature with the maximum and set the fan. When the fan already has the right value, `set()` changes nothing.

Now we only have to call this method at the right time. The result depends on two values, and
therefore we need two observers.

```java
void onAirTemperature(@Observes @Entity(AIR_TEMPERATURE) final Changed<Double> change) {
  controlFan();
}
```

```java
void onMaxTemperature(@Observes @Entity(MAX_TEMPERATURE) final Changed<Double> change) {
  controlFan();
}
```

The first one is called when the thermometer shows a different temperature. An observer does not
care where the value comes from, so it works for a sensor in the same way as for a switch.

It is easy to forget about the second one. Without it, the device would seem to work, but a new
maximum would have no effect until the temperature changes. On a calm day, this could take a long
time.

> **Observers or @Computing**
>
> In [C2-01-energy-cost](../C2-01-energy-cost) the extension found all the values that a sensor
> depends on. It can do it, because `@Computing` only computes a value. Here we want to move
> something, and thus we decide ourselves when to do it.

## Step 5 - Testing the Greenhouse

In a test we do not want to wait for a hot day. In
[GreenhouseTest.java](src/test/java/com/github/sarxos/ha/examples/greenhouse/GreenhouseTest.java) we
set the temperature with `hold()`, which we already know from
[C1-03-multiple-devices](../C1-03-multiple-devices).

```java
@Test
void test_runsFanAboveMaxTemperature() {
  probe
    .hold(AIR_TEMPERATURE, 28.5)
    .expect(FAN, true)
    .hold(AIR_TEMPERATURE, 28.0)
    .expect(FAN, false);
}
```

The maximum is 28 degrees, so the fan works at 28.5 and stops at 28. Another test changes the
maximum while the temperature stays at 20 degrees.

```java
@Test
void test_newMaxTemperatureTakesEffectAtOnce() {
  probe
    .accept(MAX_TEMPERATURE, "19")
    .expect(FAN, true)
    .accept(MAX_TEMPERATURE, "20")
    .expect(FAN, false);
}
```

We run the tests with the following command.

```bash
mvn -f examples/C2-04-greenhouse/pom.xml test
```

## Step 6 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C2-04-greenhouse/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C2-04-greenhouse/target/quarkus-app/quarkus-run.jar
```

**Greenhouse** is visible under **Settings > Devices & services > MQTT**. After an hour, the history
of **Air temperature** shows a nice wave.

The fan is controlled by our application, and not by an automation in Home Assistant. It will work
even when Home Assistant is turned off.

## Exercise

When the temperature is close to the maximum, the fan turns on and off all the time, which is not
good for it. Let us change `controlFan()` so that the fan turns on above the maximum, but turns off
only when it is at least one degree cooler. Between these two values, the fan should stay as it is.
Such a gap is called **hysteresis**.

One of the tests will fail after this change, because it expects the fan to stop at 28 degrees. It
has to be changed too.

## Summary

We have built a device that measures, decides and acts. It observes everything that its decision
depends on, both the reading and the setting.

Sometimes many devices need the same sensors. In the next example,
[C2-05-room-climate](../C2-05-room-climate), we will write them once and use them in two rooms.
