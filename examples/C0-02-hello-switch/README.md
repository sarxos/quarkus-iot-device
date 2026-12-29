# C0-02 Hello Switch

In the previous example our device could only report a value. Now we build one that can be
controlled from Home Assistant. It has a single switch, which turns the party mode on and off.

![Hello switch! in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to run an example in dev mode, and what a device and an entity are. All of this is explained
  in [C0-01-hello-world](../C0-01-hello-world).

What we will learn:

* What a switch is, and how to declare one.
* What `State` is, and why we do not create it.
* What happens to the value when the application is restarted.

## Step 1 - Running the Example

We start the example in the same way as the previous one.

```bash
mvn -f examples/C0-02-hello-switch/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. The device has one entity, **Party mode**,
and its value is OFF. When we click the checkbox, the value changes to ON.

![The switch in the panel](src/etc/resources/panel.png)

We leave the switch ON, since we will need it in a moment.

## Step 2 - Reading the Code

Again, the whole device is one class,
[HelloSwitch.java](src/main/java/com/github/sarxos/ha/examples/helloswitch/HelloSwitch.java).

```java
@HaDevice(
  name = "Hello switch!",
  manufacturer = "sarxos",
  model = "HS-1")
public class HelloSwitch {

  @Switch(
    name = "Party mode",
    icon = "mdi:party-popper")
  State<Boolean> partyMode;
}
```

We already know `@HaDevice`. The new part is the field with the `@Switch` annotation.

* `@Switch` declares a switch, which is an entity that can be either ON or OFF. Home Assistant can
  both display its value and change it.
* `name` and `icon` define how the switch looks in Home Assistant. The icon comes from the
  [Material Design Icons](https://pictogrammers.com/library/mdi/) collection, and we refer to it by
  its name with the `mdi:` prefix. Here it is `party-popper`.
* `State<Boolean>` holds the current value of the switch, where `true` means ON and `false` means
  OFF. The extension creates this object for us, and thus we only have to declare the field.

In the previous example the sensor was a method, because its value had to be read from the computer.
The value of a switch has to be remembered, and therefore a switch is a field.

When somebody uses the switch in Home Assistant, the application receives a command. The extension
changes the value of the field and sends the new value back, so that Home Assistant always displays
the current one.

## Step 3 - Changing the Code

The application is still running, and the switch is ON. We change the name `"Party mode"` to
`"Dance mode"`, save the file and refresh the panel.

The switch has a new name, but it is still ON. This may be surprising, since live reload has just
restarted the application, and a restarted Java application does not remember its fields.

The value was kept by the MQTT broker. The extension sends every change to the broker, which stores
the last value, and after a restart the extension reads it back. We can see it in the terminal.

```
Restored values of device hello_switch from the broker - party_mode=ON
```

> **The temporary broker**
>
> In dev mode, the broker works as long as the application does. When we stop the application with
> the `q` key, the broker is removed together with the value, and the next time the switch is OFF
> again. The broker used by Home Assistant works all the time, and thus the value is safe there.

## Step 4 - Connecting to Home Assistant

This step is the same as in the previous example. We stop the application with the `q` key, build it
and start it with the address of the MQTT broker used by Home Assistant.

```bash
mvn -f examples/C0-02-hello-switch/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C0-02-hello-switch/target/quarkus-app/quarkus-run.jar
```

In Home Assistant, **Hello switch!** is visible under **Settings > Devices & services > MQTT**. The
switch on its page works in both directions. We can use it there, and the application receives the
new value.

There is also an entity called **Rejected command**. The extension adds it to every device, and we
will see what it is for in the next example.

Now we can turn the switch on, stop the application with `Ctrl+C` and start it again. The switch
becomes **Unavailable** for a while, and then it is ON again.

## Exercise

Add a second switch called **Loud music**, with the icon `mdi:music`. It takes one more field
with the `@Switch` annotation. After refreshing the panel, both switches should be visible, and each
of them should work independently.

## Summary

We have built a device that can be controlled from Home Assistant. We have also learnt that `State`
holds the value of an entity, and that this value survives a restart of the application.

A switch has only two values. In the next example, [C0-03-hello-number](../C0-03-hello-number), we
will build a device with a number that can be set.
