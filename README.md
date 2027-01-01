# Quarkus IoT Device

**Your device is a Java class. Quarkus does the rest.**

> This project is young. The API can still change, and there is no release on Maven Central yet.

## What Is This

This is a [Quarkus](https://quarkus.io) extension that lets you write IoT devices as plain Java
classes.

You declare what the device has: sensors, switches, numbers to set. You declare how it behaves: what
to read from the hardware and how often, what to compute, how to react to a change. The extension
does everything around it. It connects the device to [Home Assistant](https://www.home-assistant.io)
over MQTT, takes commands, brings the settings back after a restart and shows the device live in a
browser.

The model of the device is checked when you build the application. A mistake in a declaration stops
the build, not the pump in your garden.

## Why

IoT in Java can look like a bad idea. A typical device has a microcontroller instead of a real CPU,
and memory counted in kilobytes. Java can run even there, for example with
[MicroEJ](https://www.microej.com), but a full JVM with its whole ecosystem does not fit.

But take something bigger, for example a Raspberry Pi Zero 2 W, and it is a completely different
story. You have a real CPU, a real operating system and half a gigabyte of memory. Quarkus feels at
home there. It moves work from the start of the application to the build, and it can compile the
application to a small native binary. Everything a device needs is then almost free: WebSocket,
REST, CDI, configuration, tests, live reload and a huge number of integrations. It would be a sin
not to use it.

Only one thing is missing, in Quarkus and in Java in general: a neat framework to describe the
device itself.

There are good tools around it, but each one solves a different problem.
[Pi4J](https://www.pi4j.com) gives you the pins of a Raspberry Pi.
[Eclipse Kura](https://eclipse.dev/kura/) is a platform for IoT gateways. The
[AWS IoT Device SDK](https://github.com/aws/aws-iot-device-sdk-java-v2) connects a device to the AWS
cloud. None of them describes the device itself: what it has, how it behaves and what state it is
in.

This extension takes that pain away. You write the interesting part, the device, and leave the
plumbing to the framework. Write a device in an afternoon and see it in Home Assistant in the
evening.

## Hello World

One class, one device, one sensor. It reads the load of the computer it runs on, so you can try it
without any hardware:

```java
@HaDevice(
  name = "Hello world!",
  manufacturer = "sarxos",
  model = "HW-1")
public class HelloWorld {

  private final OperatingSystemMXBean system = getPlatformMXBean(OperatingSystemMXBean.class);

  @Sampling(every = "5s")
  @Sensor(
    name = "System load",
    unit = "%",
    icon = "mdi:cpu-64-bit")
  long systemLoad() {
    return round(100 * system.getCpuLoad());
  }
}
```

That is all. The framework calls the method every 5 seconds and publishes the result. Home Assistant
finds the device by itself and shows its sensor:

![Hello world! in Home Assistant](docs/pictures/hello-world-home-assistant.png)

The device also reports its availability. When the application stops, Home Assistant shows its
entities as **Unavailable**, and they come back when it starts again. The same happens when a sensor
gives no value at the start, for example because its cable is broken. The device then waits for the
first value.

The sensor has a unit, so Home Assistant draws its history:

![History of the system load](docs/pictures/hello-world-history.png)

To read a real sensor, change the body of the method. The complete application is in
[examples/C0-01-hello-world](examples/C0-01-hello-world).

Every device also gets a **Rejected command** event. It says which command the device refused, and
why.

There is no MQTT code, no JSON and no configuration of the entities in Home Assistant.

## Learn Step by Step

The [examples](examples/README.md) are a path from this device to a complete application. The name
of each one starts with its complexity, from C0, a single class, to C5, an application with several
devices and its own web page. Every example adds only a few new things and explains them in its own
README.

## Dev UI

In dev mode the extension adds a **Home Assistant** card to the Quarkus Dev UI. You can see and test
your devices there, also without Home Assistant. Quarkus starts an MQTT broker in Docker for you.

![Home Assistant card in the Dev UI](docs/pictures/dev-ui.png)

**Devices** opens a panel with the live values of all entities. You can also flip switches and set
numbers there:

![Devices in the Dev UI](docs/pictures/dev-ui-devices.png)

**Lovelace** gives you a ready dashboard card for every device. Copy it and paste it in Home
Assistant:

![Dashboard card in the Dev UI](docs/pictures/dev-ui-lovelace.png)

**AsyncAPI** documents the MQTT topics and messages of your devices, and **AsyncAPI Spec** is the
same document as JSON.

## Copyright

Copyright 2026 Bartosz Firyn

Licensed under the [Apache License, Version 2.0](LICENSE).
