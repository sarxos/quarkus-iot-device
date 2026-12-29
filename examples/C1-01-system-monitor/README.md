# C1-01 System Monitor

The devices from the C0 level were single classes. Now we build a device from two classes, where
one of them describes the device and the other one provides the values. It shows how long the
application has been running and how much free memory it has.

![System Monitor in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to declare a sensor, and how to read it at fixed time intervals. This is explained in
  [C0-01-hello-world](../C0-01-hello-world).
* What `State` is. This is explained in [C0-02-hello-switch](../C0-02-hello-switch).

What we will learn:

* What a bean is, and how to use one as the source of a sensor.
* What a device class and a state class are.
* How to test a device.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C1-01-system-monitor/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. The device has two sensors. **Uptime**
changes every second, and **Free memory** changes every 10 seconds.

![The device in the panel](src/etc/resources/panel.png)

## Step 2 - Reading the Values

The values come from the class
[SystemInfo.java](src/main/java/com/github/sarxos/ha/examples/systemmonitor/SystemInfo.java). It
knows nothing about Home Assistant. It only has methods which return numbers, and this is one of
them.

```java
public long freeMemory() {

  final var freeBytes = Runtime
    .getRuntime()
    .freeMemory();

  return freeBytes / BYTES_PER_MIB;
}
```

Java gives the free memory in bytes. We divide it by the number of bytes in one MiB, because large
numbers are difficult to read.

The class itself begins as follows.

```java
@Singleton
public class SystemInfo {
```

The `@Singleton` annotation makes the class a bean. We do not create it with `new`. Quarkus creates
one object of this class and gives it to everyone who needs it.

The uptime needs one more thing, which is the time when the application was started.

```java
@Inject
TimeService time;

private Instant startedAt;

@PostConstruct
void rememberStart() {
  startedAt = time.now();
}
```

* `@Inject` asks Quarkus for another bean. `TimeService` is a clock provided by the extension. We
  use it instead of `Instant.now()`, because in tests we can move it forward.
* `@PostConstruct` marks a method that is called once, right after the bean is created.

The `uptime()` method returns the number of seconds between `startedAt` and the current time.

> **Beans**
>
> A bean is an object which is created and managed by Quarkus. Beans can use each other with
> `@Inject`, and thus we do not have to connect them by hand. More about them can be found in the
> [introduction to CDI](https://quarkus.io/guides/cdi).

## Step 3 - Describing the Device

The device is described by the class
[SystemMonitor.java](src/main/java/com/github/sarxos/ha/examples/systemmonitor/SystemMonitor.java).

```java
@HaDevice(
  id = "jvm_sysmon",
  name = "System Monitor",
  manufacturer = "MOM S.A.",
  model = "MOM-001-SYSMON")
public class SystemMonitor {
```

The new part is `id`, which is the identifier of the device. So far, the extension created it from
the name of the class. Here we choose our own, because `system_monitor` is a common name and another
device could already use it.

The first sensor is the uptime.

```java
@Sampling(every = "1s")
@Sensor(
  name = "Uptime",
  unit = "s",
  deviceClass = DURATION,
  stateClass = TOTAL_INCREASING)
State<Long> uptime = Source.of(SystemInfo::uptime);
```

In the first example a sensor was a method. Here it is a field, and `Source.of` defines where its
value comes from. Every second, the extension calls the `uptime()` method of the `SystemInfo` bean
and stores the result in the field.

There are also two new properties.

* `deviceClass` defines what is measured. Here it is a duration, and Home Assistant uses this
  information to choose a suitable icon. This is why we did not have to set one.
* `stateClass` defines how the value behaves. `TOTAL_INCREASING` is for values that only grow, and
  start from zero after a restart.

The second sensor is the free memory.

```java
@Sampling(every = "10s")
@Sensor(
  name = "Free memory",
  unit = "MiB",
  deviceClass = DATA_SIZE,
  stateClass = MEASUREMENT)
State<Long> freeMemory = Source.of(SystemInfo::freeMemory);
```

It is declared in the same way. The memory goes up and down, and thus its state class is
`MEASUREMENT`. Since it does not have to be read very often, we read it every 10 seconds.

## Step 4 - Testing the Device

We can check that the device works without Home Assistant and without the panel. The test is in
[SystemMonitorTest.java](src/test/java/com/github/sarxos/ha/examples/systemmonitor/SystemMonitorTest.java).

```java
@QuarkusTest
class SystemMonitorTest {
```

```java
@Inject
DeviceProbe<SystemMonitor> probe;

@Test
void test_uptimeGrowsWithTime() {

  probe.tick();

  final long before = probe.get(UPTIME);

  probe
    .advance(ofSeconds(10))
    .expect(UPTIME, before + 10);
}
```

The `@QuarkusTest` annotation starts the application for the test. `DeviceProbe` is a tool that lets
us control the device from a test.

* `tick()` moves the clock one second forward, and the sensors are read.
* `get()` returns the value of an entity.
* `advance()` moves the clock forward by the given time.
* `expect()` checks that the entity has the expected value.

The test does not really wait 10 seconds, because the clock is moved by the probe. This is why
`SystemInfo` uses `TimeService`.

`UPTIME` is the identifier of the entity. It comes from the `SystemMonitorMeta` class, which the
extension generates for every device. We will look at it more closely on the C2 level. If we
changed the name of the field, the test would no longer compile, and thus we would notice it at
once.

We run the test with the following command.

```bash
mvn -f examples/C1-01-system-monitor/pom.xml test
```

## Step 5 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C1-01-system-monitor/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C1-01-system-monitor/target/quarkus-app/quarkus-run.jar
```

**System Monitor** is visible under **Settings > Devices & services > MQTT**. When we click a
sensor, Home Assistant shows the history of its value.

## Exercise

Add a third sensor called **Threads**, which shows the number of threads in the application. First,
add a method to `SystemInfo`. The number can be read with the following expression.

```java
ManagementFactory.getThreadMXBean().getThreadCount()
```

Then, add a field to `SystemMonitor` and connect it to this method with `Source.of`. The state class
should be `MEASUREMENT`, and there is no need to set the unit or the device class.

## Summary

We have built a device from two classes. `SystemInfo` reads the values and `SystemMonitor`
describes how they look in Home Assistant. We have also written a test which checks the device
without waiting for real time to pass.

In the next example, [C1-02-laptop](../C1-02-laptop), we will read the battery of a laptop, and we
will meet a sensor that can only be ON or OFF.
