# C0-03 Hello Number

In the previous example our device had a switch, which has only two values. Now we build a device
with a number that can be set from Home Assistant. It counts the coffees we had today.

![Hello number! in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to declare an entity as a field, and what `State` is. Both are explained in
  [C0-02-hello-switch](../C0-02-hello-switch).

What we will learn:

* How to declare a number, and how to limit its values.
* What happens when somebody sends a wrong value.
* How to change a setting without changing the code.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C0-03-hello-number/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. The device has one entity, **Coffees
today**, and its value is 1. We type 4 and press Enter, and the number is changed.

![The number in the panel](src/etc/resources/panel.png)

## Step 2 - Reading the Code

The device is one class again,
[HelloNumber.java](src/main/java/com/github/sarxos/ha/examples/hellonumber/HelloNumber.java).

```java
@Numeric(
  name = "Coffees today",
  unit = "cups",
  min = 0,
  max = 10,
  step = 1,
  initial = 1,
  icon = "mdi:coffee")
State<Integer> coffeesToday;
```

The field looks similar to the switch from the previous example. This time, it has the `@Numeric`
annotation, which declares a number that can be set.

* `name`, `unit` and `icon` define how the number looks in Home Assistant.
* `min` and `max` define the range of allowed values.
* `step` is the difference between two neighbouring values. Here it is 1, since we count whole cups.
* `initial` is the value that the number has when the device is started for the first time.

The type of the value is `Integer`, because half a coffee does not count. If we needed fractions, we
would use `State<Double>`.

## Step 3 - Sending a Wrong Value

The number can be from 0 to 10. Let us type 11 in the panel and press Enter. The value goes back to
4, and the panel displays the reason.

```
Coffees today - Value 11 of coffees_today is outside range [0.0..10.0]
```

The extension checks every command before it changes the value. When the value is not allowed, the
command is rejected and the number stays as it was. We only have to declare the range, and thus
there is no need to check the value in the code.

## Step 4 - Changing the Configuration

Let us assume that we would like to start the day with 3 coffees instead of 1. We could change
`initial` in the code, but there is another way. The value can also be set in
[application.properties](src/main/resources/application.properties), where the last line is
commented out.

```properties
#quarkus.iot-device.entities.coffees_today.initial = 3
```

We stop the application with the `q` key, remove the `#` character from the beginning of the line
and start the application again. The value in the panel is now 3.

The name of the setting contains `coffees_today`, which is the identifier of the entity. The panel
displays it next to the name. A value from the configuration is more important than the one from the
annotation, and thus the same application can be used with different settings.

We had to stop the application, because `initial` is used only when there is no other value. After
live reload, the number would be restored from the MQTT broker, as we have seen in the previous
example.

> **The application.properties file**
>
> Every Quarkus application has this file. It contains the settings of the application, of Quarkus
> and of the extensions, for example the address of the MQTT broker. All of them can be changed
> without touching the code. The details are in the
> [configuration guide](https://quarkus.io/guides/config).

## Step 5 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C0-03-hello-number/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C0-03-hello-number/target/quarkus-app/quarkus-run.jar
```

In Home Assistant, **Hello number!** is visible under **Settings > Devices & services > MQTT**, and
the number can be changed on its page. Home Assistant knows the range too, and thus it does not
allow us to enter 11.

A wrong value can still come from another program that uses the same broker. The device rejects it,
and the **Rejected command** entity shows when it happened. Its attributes contain the value and the
reason.

## Exercise

Add a second number called **Water today**, in litres. It should accept values from 0 to 5 with a
step of 0.25, so its type has to be `State<Double>`. After refreshing the panel, try to set it to
1.5 and then to 6.

## Summary

We have built a device with a number and declared which values are allowed. We have also seen that
wrong values are rejected, and that a setting can be changed in the configuration.

This was the last example on the C0 level. We already know a sensor, a switch and a number, and most
devices are built from them. In the next example,
[C1-01-system-monitor](../C1-01-system-monitor), we will build a device from more than one class.
