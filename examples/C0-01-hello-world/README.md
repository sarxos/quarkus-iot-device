# C0-01 Hello World

In this example we build the simplest possible device. It has a single sensor, which shows how busy
the computer is.

![Hello world! in Home Assistant](../../docs/pictures/hello-world-home-assistant.png)

What one needs to know before:

* The basics of Java. Nothing about Quarkus, MQTT or Home Assistant.

What we will learn:

* What a device and a sensor are.
* How to read a value at fixed time intervals.
* How to run an application in dev mode, and how to change it while it is running.
* How to connect the device to Home Assistant.

## Step 1 - Running the Example

First, we build the project. This has to be done only once, in the main directory of the repository.

```bash
mvn install -DskipTests
```

Then we start the example. Docker has to be running.

```bash
mvn -f examples/C0-01-hello-world/pom.xml quarkus:dev
```

After a few seconds the application is ready, and we can open <http://localhost:8080/q/ha/> in the
browser. This page is called the panel, and it shows our device. The value changes every 5 seconds.

![The device in the panel](src/etc/resources/panel.png)

> **Dev mode and Docker**
>
> Our device is a [Quarkus](https://quarkus.io) application, and `quarkus:dev` starts it in dev
> mode, which is meant for writing code.
>
> The device communicates with Home Assistant through an MQTT broker, which is a server that passes
> messages between programs. Since we have not configured any, Quarkus started a temporary one in
> Docker. This feature is called [Dev Services](https://quarkus.io/guides/dev-services).

## Step 2 - Reading the Code

The whole device is one class,
[HelloWorld.java](src/main/java/com/github/sarxos/ha/examples/helloworld/HelloWorld.java).

### The Device

```java
@HaDevice(
  name = "Hello world!",
  manufacturer = "sarxos",
  model = "HW-1")
public class HelloWorld {
```

This is a plain Java class with one annotation, `@HaDevice`, and it is this annotation that makes it
special. The extension detects it and creates a device for us.

The name, the manufacturer and the model are displayed in Home Assistant.

### The Sensor

```java
@Sampling(every = "5s")
@Sensor(
  name = "System load",
  unit = "%",
  icon = "mdi:cpu-64-bit")
long systemLoad() {
  return round(100 * system.getCpuLoad());
}
```

This is a plain Java method which returns the load of the processor in percent. The `system` object
comes from the JDK. The two annotations turn the method into a sensor.

* `@Sensor` declares a sensor, which is a value that Home Assistant can display but cannot change.
  Here we give it a name, a unit and an icon.
* `@Sampling` defines how often the value is read. In our case, the method is called every 5
  seconds.

A sensor is one kind of **entity**. A device can have many entities, and in the next examples we
will meet other kinds, such as switches and numbers.

That is all the code we need. The extension reads the sensor and sends its value to Home Assistant,
and thus we do not have to deal with timers or MQTT messages.

## Step 3 - Changing the Code

The application is still running, so let us change it. We replace `"5s"` with `"1s"`, save the file
and refresh the panel. The value now changes every second.

There was no need to restart anything. In dev mode, Quarkus detects the change, compiles the code
and restarts the application for us. This is called live reload.

Now let us see what happens when we make a mistake. We replace `"1s"` with `"often"` and refresh the
panel again. Instead of the device, we see an error with a hint.

```
Use a period such as 60s, 5m or PT1H.
```

The extension checks the code before the application starts, and thus such mistakes are found
early. We can now change the value back to `"5s"`.

## Step 4 - Connecting to Home Assistant

For this step we need Home Assistant with the
[MQTT integration](https://www.home-assistant.io/integrations/mqtt/). Although it is the most
interesting part, it can be skipped, since the device works in the panel as well.

We stop the application with the `q` key and build it.

```bash
mvn -f examples/C0-01-hello-world/pom.xml package
```

Then we start it with the address of the MQTT broker used by Home Assistant. Here it is
`192.168.1.10`, which has to be replaced with the real address.

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C0-01-hello-world/target/quarkus-app/quarkus-run.jar
```

If the broker requires a password, it can be set in
[a configuration file](../README.md#with-your-home-assistant).

Now we open **Settings > Devices & services > MQTT** in Home Assistant, and **Hello world!** is
already there. The application announced the device, and Home Assistant added it automatically. This
is called MQTT discovery.

Home Assistant also records the values and draws a chart.

![History of the system load](../../docs/pictures/hello-world-history.png)

When we stop the application with `Ctrl+C`, the sensor becomes **Unavailable**. It comes back when
the application is started again.

## Exercise

Add a second sensor, which shows the free memory of the computer in gigabytes. The value can be read
with the following expression.

```java
system.getFreeMemorySize() / 1_000_000_000
```

It takes one more method with the same two annotations. After refreshing the panel, both sensors
should be visible.

## Summary

We have built a device with one sensor, changed it while it was running, and connected it to Home
Assistant. All it took was one class and three annotations.

So far, our device only reports a value. In the next example,
[C0-02-hello-switch](../C0-02-hello-switch), we will build one that can be controlled from Home
Assistant.
