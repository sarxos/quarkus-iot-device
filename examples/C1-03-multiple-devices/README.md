# C1-03 Multiple Devices

So far, each of our applications had one device. In this example we build an application with two of
them. The first one shows how busy the processor is, and the second one shows how full the disk is.

![Both devices in Home Assistant](src/etc/resources/home-assistant-devices.png)

What one needs to know before:

* What a bean is, and how to connect it to a sensor with `Source.of`. This is explained in
  [C1-01-system-monitor](../C1-01-system-monitor).
* How to set an icon. This is explained in [C1-02-laptop](../C1-02-laptop).

What we will learn:

* How to put more than one device in an application.
* How devices and their entities are identified.
* How to test two devices together.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C1-03-multiple-devices/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. This time there are two devices,
**Processor** and **Disk**. Each of them has one sensor called **Usage**.

![Both devices in the panel](src/etc/resources/panel.png)

## Step 2 - Reading the Code

The first device is described by the class
[Processor.java](src/main/java/com/github/sarxos/ha/examples/multipledevices/Processor.java).

```java
@HaDevice(
  name = "Processor",
  manufacturer = "sarxos",
  model = "MD-CPU")
public class Processor {

  @Sampling(every = "5s")
  @Sensor(
    name = "Usage",
    unit = "%",
    stateClass = MEASUREMENT,
    icon = "mdi:cpu-64-bit")
  State<Long> usage = Source.of(Computer::processorUsage);
}
```

The second one is described by the class
[Disk.java](src/main/java/com/github/sarxos/ha/examples/multipledevices/Disk.java).

```java
@HaDevice(
  name = "Disk",
  manufacturer = "sarxos",
  model = "MD-DISK")
public class Disk {

  @Sampling(every = "1m")
  @Sensor(
    name = "Usage",
    unit = "%",
    stateClass = MEASUREMENT,
    icon = "mdi:harddisk")
  State<Long> usage = Source.of(Computer::diskUsage);
}
```

There is nothing new in these classes, and this is the whole point. The extension finds every class
with the `@HaDevice` annotation and creates a device for each of them. We do not have to register
them anywhere.

Each device has its own pace. The processor is read every 5 seconds, because its usage changes all
the time. The disk fills up slowly, and thus it is enough to read it once a minute.

Both devices take their values from the same bean, which is
[Computer.java](src/main/java/com/github/sarxos/ha/examples/multipledevices/Computer.java).

```java
public long processorUsage() {
  return round(100 * system.getCpuLoad());
}
```

It has one method for the processor and one for the disk. The bean does not know who reads it, and
therefore many devices can share it.

## Step 3 - Identifying the Devices

Both sensors have the same name, and the same field name too. They do not get mixed up, because
every value is identified by two parts, which are the identifier of the device and the identifier
of the entity.

| Device | Entity | Entity in Home Assistant |
| --- | --- | --- |
| `processor` | `usage` | `sensor.processor_usage` |
| `disk` | `usage` | `sensor.disk_usage` |

The identifier of a device comes from the name of the class, unless we set `id` in the `@HaDevice`
annotation. The identifier of an entity comes from the name of the field.

This means that entities can have the same identifier only when they belong to different devices.
Let us see what happens otherwise. While the application is running, we give the disk the
identifier of the processor.

```java
@HaDevice(
  id = "processor",
  name = "Disk",
  manufacturer = "sarxos",
  model = "MD-DISK")
```

After saving the file and refreshing the page, we see an error instead of the panel.

```
Device processor has 2 members that map to the same entity usage
```

The extension checks the identifiers when the application is built, and thus such a mistake never
gets to Home Assistant. When we remove the line with `id` and refresh the page again, both devices
are back.

## Step 4 - Testing Two Devices

In the test, each device has its own probe. The whole test is in
[MultipleDevicesTest.java](src/test/java/com/github/sarxos/ha/examples/multipledevices/MultipleDevicesTest.java).

```java
@Inject
DeviceProbe<Processor> processor;

@Inject
DeviceProbe<Disk> disk;
```

One of the tests checks that the two sensors are really separate.

```java
processor.hold(ProcessorMeta.Entities.USAGE, 7L);
disk.hold(DiskMeta.Entities.USAGE, 93L);

processor.expect(ProcessorMeta.Entities.USAGE, 7);
disk.expect(DiskMeta.Entities.USAGE, 93);
```

The `hold()` method sets a value and keeps it, so that the next reading does not replace it. We
need it here, because the real usage of the processor is different every time. At the end of the
test, the `release()` method lets the sensors work normally again.

We run the tests with the following command.

```bash
mvn -f examples/C1-03-multiple-devices/pom.xml test
```

## Step 5 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C1-03-multiple-devices/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C1-03-multiple-devices/target/quarkus-app/quarkus-run.jar
```

Both devices are visible under **Settings > Devices & services > MQTT**. Although they come from one
application, Home Assistant treats them as two separate devices. Each has its own page, and each can
be assigned to a different area.

![The disk in Home Assistant](src/etc/resources/home-assistant-device.png)

They share one connection to the broker. If we stop the application, both become unavailable.

## Exercise

Add a third device called **Memory**, which shows how much of the memory is used. First, add a
`memoryUsage()` method to `Computer`. The existing `system` field has two methods that will help,
`getTotalMemorySize()` and `getFreeMemorySize()`. Then, create a `Memory` class similar to `Disk`.
The `mdi:memory` icon suits it well.

After refreshing the panel, there should be three devices.

## Summary

We have built an application with two devices, which share one bean. We have also learnt that an
entity is identified by its device and its own name, and that the extension does not let two of
them collide.

In the next example, [C1-04-diagnostics](../C1-04-diagnostics), we will add ready sensors to a
device without writing them.
