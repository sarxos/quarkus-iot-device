# C2-05 Room Climate

In this example we measure the climate of two rooms, a bathroom and a cellar. Both need the same
sensors, but we write them only once, in an interface called a mixin.

![The bathroom in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* What a mixin is. We used a ready one in [C1-04-diagnostics](../C1-04-diagnostics).
* How to compute a value from other entities with `@Computing`. This is explained in
  [C2-01-energy-cost](../C2-01-energy-cost).
* How to put more than one device in an application. This is explained in
  [C1-03-multiple-devices](../C1-03-multiple-devices).

What we will learn:

* How to write a mixin that needs something from the device.
* How a mixin can compute new values from its own sensors.
* How a change in a mixin affects all devices that use it.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C2-05-room-climate/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. There are two devices, **Bathroom** and
**Cellar**, and each has the same four entities.

![Both rooms in the panel](src/etc/resources/panel.png)

We do not need any hardware, because the probes are simulated. In the bathroom somebody takes a
shower every five minutes, and thus the humidity goes up and down. In the cellar it is always cold
and humid.

## Step 2 - Asking the Device for a Probe

The mixin is the interface
[RoomClimate.java](src/main/java/com/github/sarxos/ha/examples/roomclimate/RoomClimate.java). It
begins with a method that has no body.

```java
ClimateProbe climateProbe();
```

The `Diagnostics` mixin did not need anything from the device, because the uptime is the same
everywhere. The temperature is different in every room, and only the device knows which probe
measures it. This is why the mixin asks the device for the probe. A class that implements the
interface must have this method, otherwise it does not compile.

The method has no annotation such as `@Sensor`, and thus it is not an entity.

`ClimateProbe` is a small interface with two methods, `temperature()` and `humidity()`. Each room
has its own class that implements it.

## Step 3 - Writing the Sensors

Now the mixin can read the probe. This is the temperature, and the humidity is written in the same
way.

```java
@Sampling(every = "10s")
@Sensor(
  name = "Temperature",
  unit = "°C",
  deviceClass = TEMPERATURE,
  stateClass = MEASUREMENT)
default double temperature() {
  return climateProbe().temperature();
}
```

The other two entities are computed. The dew point is the temperature at which water from the air
settles on walls and windows.

```java
@Computing
@Sensor(
  name = "Dew point",
  unit = "°C",
  deviceClass = TEMPERATURE,
  stateClass = MEASUREMENT)
default double dewPoint() {

  final var dryness = 100 - humidity();
  final var dewPoint = temperature() - dryness / 5;

  return Math.round(dewPoint * 10) / 10.0;
}
```

The formula is only an approximation, and it is not important here. What matters is that we call
`temperature()` and `humidity()` like ordinary methods. Such a call does not read the probe again,
it returns the last value of the entity. When one of these values changes, the extension computes
the dew point once more.

The last entity is a binary sensor, which is ON when the air is so humid that mould can grow.

```java
@Computing
@BinarySensor(
  name = "Mould risk",
  deviceClass = PROBLEM)
default boolean mouldRisk() {
  return humidity() > MAX_SAFE_HUMIDITY;
}
```

`MAX_SAFE_HUMIDITY` is a constant in the same interface, equal to 70 percent. The device class
`PROBLEM` makes Home Assistant display **Problem** and **OK** instead of ON and OFF.

When the application starts, the log contains warnings that the dew point and the mould risk could
not be computed. At this moment the probes have not been read yet, and there is nothing to compute
from. The values appear right after the first reading.

## Step 4 - Using the Mixin

All that is left for the device is to provide the probe. This is the whole class of the bathroom,
[Bathroom.java](src/main/java/com/github/sarxos/ha/examples/roomclimate/Bathroom.java).

```java
@HaDevice(
  name = "Bathroom",
  manufacturer = "sarxos",
  model = "RC-1")
public class Bathroom implements RoomClimate {

  @Inject
  BathroomProbeSim probe;

  @Override
  public ClimateProbe climateProbe() {
    return probe;
  }
}
```

[Cellar.java](src/main/java/com/github/sarxos/ha/examples/roomclimate/Cellar.java) looks the same,
but it returns a different probe. If we wanted to measure one more room, we would add one more
class like this.

## Step 5 - Changing the Mixin

Let us check what happens when the mixin changes. While the application is running, we add one more
method to `RoomClimate`.

```java
@Computing
@Sensor(
  name = "Temperature in Fahrenheit",
  unit = "°F")
default double fahrenheit() {
  return temperature() * 1.8 + 32;
}
```

After saving the file and refreshing the panel, both rooms have a new sensor, although we have not
touched their classes.

> **Interface or superclass**
>
> We could also put the sensors in a class, and let `Bathroom` and `Cellar` extend it. This works
> too, but a Java class can extend only one class. It can implement many interfaces, and thus a
> device can be built from several mixins. The price is that an interface has no fields, only
> constants. This is why the entities of a mixin are always methods.

## Step 6 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C2-05-room-climate/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C2-05-room-climate/target/quarkus-app/quarkus-run.jar
```

**Bathroom** and **Cellar** are visible under **Settings > Devices & services > MQTT**. Home
Assistant does not know anything about the mixin. It sees two devices, and each has its own
sensors.

## Exercise

The probe in the cellar works on a battery. Write a second mixin called `BatteryPowered`, with a
method `int readBattery()` that the device has to provide, and with two entities. **Battery level**
is a sensor that reads this method every 10 seconds. **Battery low** is a computed binary sensor,
which is ON when the level is 20 percent or less.

Then, add the mixin to the cellar, next to `RoomClimate`. The `readBattery()` method can return a
constant number, for example 15. After refreshing the panel, the cellar should have six entities,
and the bathroom still four.

## Summary

We have described the climate of a room once, and used it in two devices. The mixin says which
sensors a room has and how to compute them, and the device says only where the values come from.

This was the last example on the C2 level. In the next example,
[C3-01-leak-guard](../C3-01-leak-guard), we will build a device that protects a house from water,
and refuses commands that are not safe.
