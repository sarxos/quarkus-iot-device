# laptop

The laptop that the application runs on, as a device in Home Assistant. It needs no extra hardware.

**This example works only on Linux.** It reads the files in which Linux gives the state of the
computer, in `/sys/class/power_supply` and `/proc`. Windows and macOS do not have them.

![Dell Laptop in Home Assistant](src/etc/resources/laptop-home-assistant.png)

## Entities

| Entity | What it shows | Where the value comes from |
|---|---|---|
| Battery level | Charge left, in percent | `capacity` in `/sys/class/power_supply/BAT0` |
| Battery charging | ON when the laptop is plugged in, also with a full battery | `status` in the same directory |
| Battery low | ON at 20 percent or less | `capacity` in the same directory |
| Uptime | Seconds since the laptop started | `/proc/uptime` |
| Load | Load of all processors, in percent | the JDK |
| Free memory | Memory that programs can still use, in percent | `/proc/meminfo` |

## How it works

The device class, [Laptop](src/main/java/com/github/sarxos/ha/examples/laptop/Laptop.java), only
declares the entities. Each one says where its value comes from and how often to read it:

```java
@Sampling(every = "10s")
@Sensor(
	name = "Battery level",
	unit = "%",
	deviceClass = SensorDeviceClass.BATTERY,
	stateClass = MEASUREMENT)
State<Integer> batteryLevel = Source.of(Battery::level);
```

Two beans read the files, [Battery](src/main/java/com/github/sarxos/ha/examples/laptop/Battery.java)
and [Computer](src/main/java/com/github/sarxos/ha/examples/laptop/Computer.java). They know nothing
about Home Assistant.

## Icons

Home Assistant picks the icon of an entity from its device class. The class `BATTERY` does more: it
puts the battery level with an icon next to the device, here in the top right corner and also in the
list of devices. `BATTERY_CHARGING` adds the lightning to that icon.

No device class fits the load and the free memory in percent, so these two set their own icon:

```java
@Sampling(every = "5s")
@Sensor(
	name = "Load",
	unit = "%",
	stateClass = MEASUREMENT,
	icon = "mdi:cpu-64-bit")
State<Long> load = Source.of(Computer::load);
```

The names of icons are at [Material Design Icons](https://pictogrammers.com/library/mdi/).

## Running

Run both commands in the root directory of the repository. The first one builds all modules:

```bash
mvn install -DskipTests
```

```bash
mvn -pl examples/laptop quarkus:dev
```

In dev mode Dev Services starts Mosquitto in Docker, so no broker is needed. To see the laptop in
your Home Assistant, set the address of its broker in
[application.properties](src/main/resources/application.properties) and run the built application:

```bash
java -jar examples/laptop/target/quarkus-app/quarkus-run.jar
```

Some laptops have their battery in another directory, for example `BAT1`. List them with
`ls /sys/class/power_supply` and set `laptop.battery` in the same file. After a change in this file,
build the application again.
