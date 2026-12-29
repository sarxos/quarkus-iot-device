# C1-04 Diagnostics

In [C1-01-system-monitor](../C1-01-system-monitor) we wrote two sensors, which show how long the
application has been running and how much memory is free. They are useful in every device, but
nobody wants to write them every time. In this example we add them to a smart plug with a single
word.

![Smart plug in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to declare a switch, as explained in [C0-02-hello-switch](../C0-02-hello-switch).
* What the device class and the state class of a sensor are, as explained in
  [C1-01-system-monitor](../C1-01-system-monitor).

What we will learn:

* How to add ready diagnostic sensors to a device.
* How a device can take its entities from an interface.
* How to write such an interface on our own.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C1-04-diagnostics/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. The device has three entities, a switch
called **Power** and two sensors, **Free memory** and **Uptime**.

![The smart plug in the panel](src/etc/resources/panel.png)

## Step 2 - Reading the Code

The device is one class,
[SmartPlug.java](src/main/java/com/github/sarxos/ha/examples/diagnostics/SmartPlug.java).

```java
@HaDevice(
  name = "Smart plug",
  manufacturer = "sarxos",
  model = "SP-1")
public class SmartPlug implements Diagnostics {

  @Switch(
    name = "Power",
    icon = "mdi:power-socket-eu")
  State<Boolean> power;
}
```

The class declares only the switch. The two sensors come from the `Diagnostics` interface, which is
a part of the extension. This is how one of them is written there.

```java
public interface Diagnostics {

  @Sampling(every = "60s")
  @Sensor(
    name = "Uptime",
    unit = "s",
    deviceClass = DURATION,
    stateClass = TOTAL_INCREASING)
  default long uptime() {
    ...
  }
}
```

It is a sensor like any other, with the annotations we already know. The only difference is that the
method is in an interface, and thus it has the `default` keyword. A class that implements the
interface inherits the method, and the extension treats it as if it were written in the device.

An interface which adds something ready to a class is called a **mixin**. A Java class can extend
only one class, but it can implement many interfaces, and thus a device can use many mixins.

## Step 3 - Removing the Interface

Let us check that the sensors really come from the interface. The application is still running, so
we remove `implements Diagnostics` from the class, save the file and refresh the panel. Only the
switch is left.

When we put the interface back and refresh the panel again, both sensors return.

## Step 4 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C1-04-diagnostics/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C1-04-diagnostics/target/quarkus-app/quarkus-run.jar
```

In Home Assistant, **Smart plug** is visible under **Settings > Devices & services > MQTT**. The
sensors are read every minute, and Home Assistant records their history. If **Uptime** drops to
zero, the application has been restarted. If **Free memory** gets lower day by day, the application
may have a memory leak.

## Exercise

Create a new mixin, an interface called `JvmInfo` with one sensor, **Threads**, which
shows the number of threads in the application. The value can be read with the following expression.

```java
ManagementFactory.getThreadMXBean().getThreadCount()
```

Then add `JvmInfo` to the smart plug, next to `Diagnostics`. After refreshing the panel, the device
should have four entities.

## Summary

We have added two sensors to a device without writing them. We have also learnt that entities can be
declared in an interface, and that many devices can share it.

This was the last example on the C1 level. So far, our sensors have only read their values from
somewhere. In the next example, [C2-01-energy-cost](../C2-01-energy-cost), we will build a sensor
that computes its value from other entities.
