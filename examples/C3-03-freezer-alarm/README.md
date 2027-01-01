# C3-03 Freezer Alarm

In this example we watch the temperature in a freezer. When it is too warm inside, the device raises
an alarm. The probe hangs on a cable that somebody can pull out, and thus the alarm must also work
when the probe does not answer.

![Freezer Alarm in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to compute a value from other entities with `@Computing`. This is explained in
  [C2-01-energy-cost](../C2-01-energy-cost).
* How to replace the reading of a sensor with our own value. This is explained in
  [C3-01-leak-guard](../C3-01-leak-guard).
* What the `Diagnostics` interface adds to a device. This is explained in
  [C1-04-diagnostics](../C1-04-diagnostics).

What we will learn:

* What happens when a sensor cannot be read.
* How to tell a good reading from an old one.
* How to build one alarm from two different causes.
* How to test a failure of the hardware.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C3-03-freezer-alarm/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. The temperature is -18 °C and the **Alarm**
is OFF. The highest safe temperature is set by **Max temperature**, and it is -15 °C.

Let us warm the freezer up. We replace the reading of the probe with -10, in the same way as we did
with the leak.

```bash
docker exec $(docker ps -q -f ancestor=eclipse-mosquitto:2.0.15) mosquitto_pub -t home/freezer_alarm/temperature/set -m -10
```

The alarm is ON.

![The warm freezer in the panel](src/etc/resources/panel.png)

An empty message brings the real reading back, and the alarm is OFF again.

```bash
docker exec $(docker ps -q -f ancestor=eclipse-mosquitto:2.0.15) mosquitto_pub -t home/freezer_alarm/temperature/set -n
```

## Step 2 - Pulling out the Cable

The probe is described by the interface
[FreezerProbe.java](src/main/java/com/github/sarxos/ha/examples/freezeralarm/FreezerProbe.java).

```java
public interface FreezerProbe {

  double temperature();

  boolean isConnected();
}
```

When the cable is pulled out, there is no temperature to return. The simulator,
[FreezerProbeSim.java](src/main/java/com/github/sarxos/ha/examples/freezeralarm/FreezerProbeSim.java),
throws an exception then, just as a driver of a real probe would do.

```java
@Override
public double temperature() {

  if (!connected) {
    throw new IllegalStateException("The freezer probe is not connected");
  }

  return COLD;
}
```

`COLD` is a constant equal to -18, so a connected probe always reports a cold freezer.

Let us see what the device does with it. In the simulator, we change the initial value of the
`connected` field to `false`, save the file and refresh the panel.

![The broken probe in the panel](src/etc/resources/panel-probe-failure.png)

The application has just started and there was no good reading yet, so the device does not start. It
refuses commands, and it does not compute the alarm. The log contains the following warning.

```
Sensor freezer_alarm.temperature gave no value, so device freezer_alarm does not start yet and rejects commands.
```

The probe is read again every second, and the device starts by itself when the cable is back.

> **A restart with a broken probe**
>
> A device that has not started cannot raise its alarm. When the probe is broken and the application
> is restarted, Home Assistant shows the freezer as **Unavailable**, and the alarm stays silent. So it
> is worth making an automation that also reacts when the alarm becomes unavailable for longer than a
> minute.

It is different when the cable is pulled out while the application is running. The temperature stays
at -18 °C then. It looks fine in Home Assistant, while the food is melting. The temperature alone is
not enough, and this is why the device has the **Probe failure** sensor.

Now we change `connected` back to `true`.

> **Log levels**
>
> Each message in the log has a level. `INFO` says that something has happened, `WARN` that
> something is wrong but the application still works, and `ERROR` that something has failed. In our
> own code we write them with `Log.info()`, `Log.warn()` and `Log.error()`. More about them can be
> found in the [logging guide](https://quarkus.io/guides/logging).

## Step 3 - Describing the Device

The device is described by the class
[FreezerAlarm.java](src/main/java/com/github/sarxos/ha/examples/freezeralarm/FreezerAlarm.java).
This is the sensor that watches the probe.

```java
@Sampling(every = "10s")
@BinarySensor(
  name = "Probe failure",
  deviceClass = PROBLEM)
State<Boolean> probeFailure = Source.of(FreezerAlarm::isBroken);
```

With the `PROBLEM` device class, ON means that something is wrong. Home Assistant displays
**Problem** and **OK** instead of ON and OFF.

The probe tells us whether it is connected, and we need the opposite. Therefore, the value comes
from a short method in the device class, which takes the probe as its argument.

```java
private static boolean isBroken(final FreezerProbe probe) {
  return !probe.isConnected();
}
```

The temperature is read every 10 seconds too, and **Max temperature** is an ordinary number. The
class also implements `Diagnostics`, and thus the device has the **Uptime** and **Free memory**
sensors.

## Step 4 - Computing the Alarm

There are two reasons to worry, but only one alarm.

```java
@Computing
@BinarySensor(
  name = "Alarm",
  deviceClass = PROBLEM)
boolean alarm() {
  return probeFailure.get() || isTooWarm();
}
```

The alarm is ON when the probe is broken or when the freezer is too warm. In the energy cost
example, a computed value was a number. Here it is `true` or `false`, so we use `@BinarySensor`
instead of `@Sensor`.

The temperature is checked in a separate method.

```java
private boolean isTooWarm() {
  return temperature.get() > maxTemperature.get();
}
```

When the probe cannot be read, this method compares the last good reading. It does not have to do
more, since a broken probe is reported by the other sensor.

An automation in Home Assistant, for example one that sends a message to a phone, needs only the
**Alarm**. **Temperature** and **Probe failure** tell us what to do next, whether to close the door
of the freezer or to check the cable.

## Step 5 - Testing the Failure

The tests are in
[FreezerAlarmTest.java](src/test/java/com/github/sarxos/ha/examples/freezeralarm/FreezerAlarmTest.java).
They use the simulator, which has the `setConnected()` method to pull the cable out and to put it
back.

```java
@Inject
FreezerProbeSim freezer;
```

This test checks what we could not see in the panel, a cable pulled out while the application is
running.

```java
freezer.setConnected(false);

// The temperature still looks good, because the entity keeps the last reading.

probe
  .advance(ofSeconds(10))
  .expect(TEMPERATURE, -18)
  .expect(PROBE_FAILURE, true)
  .expect(ALARM, true);
```

After 10 seconds the probe is read again. The temperature is still -18 °C, but the alarm is ON.

We run the tests with the following command.

```bash
mvn -f examples/C3-03-freezer-alarm/pom.xml test
```

## Step 6 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C3-03-freezer-alarm/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C3-03-freezer-alarm/target/quarkus-app/quarkus-run.jar
```

**Freezer Alarm** is visible under **Settings > Devices & services > MQTT**. To see the alarm there,
we set **Max temperature** to -20. The freezer has -18 °C, so it is too warm now, and the **Alarm**
shows **Problem**.

## Exercise

Add a switch called **Defrosting**. When it is ON, a warm freezer should not raise the alarm, but a
broken probe still should.

Then think about a restart. The last value of a switch is restored, so a forgotten **Defrosting**
would stay ON. We already know the annotation that prevents it, and the switch starts from its
initial value then, which is OFF.

## Summary

We have built an alarm that does not trust its own sensor. When a reading fails, the entity keeps
its last value, and the application goes on. Therefore, a device that has to be safe should also say
whether its readings are fresh.

This was the last example on the C3 level. In the next example,
[C4-01-thermostat](../C4-01-thermostat), we will meet the reducer, which describes the whole
behaviour of a device in one place.
