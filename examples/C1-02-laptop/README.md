# C1-02 Laptop

In this example we turn a laptop into a device. It shows the level of the battery, whether the
laptop is plugged in, how busy the processor is and how much memory is free.

![Dell Laptop in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* What a bean is, and how to connect it to a sensor with `Source.of`. This is explained in
  [C1-01-system-monitor](../C1-01-system-monitor).
* What the `application.properties` file is. This is explained in
  [C0-03-hello-number](../C0-03-hello-number).

What we will learn:

* What a binary sensor is.
* How Home Assistant chooses icons, and when we have to set one.
* How to read our own setting from the configuration, and how to use a different value in tests.

This example works only on Linux, because it reads the files in which Linux keeps the state of the
computer. Windows and macOS do not have them.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C1-02-laptop/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. The device has six entities.

![The laptop in the panel](src/etc/resources/panel.png)

If the battery entities have no value, the battery is probably in a different directory. We will
deal with it in step 4.

## Step 2 - Reading the Battery

Linux keeps the state of the battery in small text files. We can read them in the terminal.

```bash
cat /sys/class/power_supply/BAT0/capacity
```

The result is a single number, which is the level of the battery in percent. The bean
[Battery.java](src/main/java/com/github/sarxos/ha/examples/laptop/Battery.java) reads the same file.

```java
public int level() {

  final var capacity = directory.resolve("capacity");
  final var level = readFirstLine(capacity);

  return Integer.parseInt(level);
}
```

There are two more methods in this class. `isPluggedIn()` reads the `status` file, and `isLow()`
checks whether the level is 20 percent or less.

The second bean, [Computer.java](src/main/java/com/github/sarxos/ha/examples/laptop/Computer.java),
works in a similar way. It reads the uptime and the memory from the files in the `/proc` directory,
and the load of the processor from the JDK.

## Step 3 - Describing the Device

The device is described by the class
[Laptop.java](src/main/java/com/github/sarxos/ha/examples/laptop/Laptop.java). The level of the
battery is a sensor, and we already know all of its properties.

```java
@Sampling(every = "10s")
@Sensor(
  name = "Battery level",
  unit = "%",
  deviceClass = SensorDeviceClass.BATTERY,
  stateClass = MEASUREMENT)
State<Integer> batteryLevel = Source.of(Battery::level);
```

### The Binary Sensor

```java
@Sampling(every = "10s")
@BinarySensor(
  name = "Battery charging",
  deviceClass = BATTERY_CHARGING)
State<Boolean> batteryCharging = Source.of(Battery::isPluggedIn);
```

`@BinarySensor` declares a sensor that can be either ON or OFF. It looks like a switch, but Home
Assistant can only display it. Since its value is not a number, it has no unit and no state class.

The device class changes the way in which the value is displayed. The panel shows ON, whereas Home
Assistant shows **Charging**. In the same way, **Battery low** is displayed as **Normal** or
**Low**.

### The Icons

Home Assistant chooses an icon by the device class. The battery is a good example, because its icon
changes with the level. The level is also displayed at the top of the device page.

There is no device class for the load of the processor, and thus we set the icon ourselves.

```java
@Sampling(every = "5s")
@Sensor(
  name = "Load",
  unit = "%",
  stateClass = MEASUREMENT,
  icon = "mdi:cpu-64-bit")
State<Long> load = Source.of(Computer::load);
```

## Step 4 - Changing the Configuration

Laptops are different, and the battery is not always in the same directory. This is why we do not
write its path in the code. The `Battery` bean takes it from the configuration.

```java
@ConfigProperty(name = "laptop.battery")
Path directory;
```

`@ConfigProperty` asks Quarkus for the value of the `laptop.battery` setting. It is defined in
[application.properties](src/main/resources/application.properties).

```properties
laptop.battery = /sys/class/power_supply/BAT0
```

If our battery is in a different directory, for example `BAT1`, it is enough to change this line.
The following command shows which directories exist. The name of the battery usually begins with
`BAT`.

```bash
ls /sys/class/power_supply
```

We can also use this setting to pretend that the battery is almost empty. We create a directory with
two files.

```bash
mkdir -p /tmp/battery
```

```bash
echo 15 > /tmp/battery/capacity
```

```bash
echo Discharging > /tmp/battery/status
```

Then we set `laptop.battery` to `/tmp/battery` and refresh the panel. The level is 15 percent, and
**Battery low** is ON. The application is still running, so we can write another number to the
`capacity` file and see it in the panel after 10 seconds at most.

When we have finished, we change the setting back.

> **Profiles**
>
> The configuration file contains one more line with the same setting.
>
> ```properties
> %test.laptop.battery = target/laptop/battery
> ```
>
> The `%test` prefix is the name of a profile. Quarkus uses this value only in tests, and thus the
> tests can write their own files and work on a computer without a battery. The other profiles are
> `%dev` for dev mode and `%prod` for the application that we build and run. More about them can be
> found in the [configuration guide](https://quarkus.io/guides/config-reference#profiles).

## Step 5 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C1-02-laptop/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C1-02-laptop/target/quarkus-app/quarkus-run.jar
```

**Dell Laptop** is visible under **Settings > Devices & services > MQTT**. The name and the model
can be changed in the `@HaDevice` annotation.

Now Home Assistant can use the values in automations. It could, for example, send a notification
when **Battery low** is ON.

## Exercise

Add a binary sensor called **Memory low**, which is ON when less than 10 percent of the memory is
free. First, add a method to `Computer`, which uses the existing `freeMemory()` method. Then, add a
field to `Laptop` and set its device class to `BinarySensorDeviceClass.PROBLEM`.

## Summary

We have built a device that reads real data from the computer. We have also learnt how to declare a
binary sensor, how icons are chosen, and how to keep a setting outside the code.

So far, each of our applications had one device. In the next example,
[C1-03-multiple-devices](../C1-03-multiple-devices), we will build an application with two.
