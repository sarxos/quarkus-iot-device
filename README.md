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

## Example

One class, one device. A motion sensor is connected to pin GPIO17 of a Raspberry Pi, and
[Pi4J](https://www.pi4j.com) reads the pin:

```java
@HaDevice(name = "Motion Alarm")
public class MotionAlarm {

	private final DigitalInput pin = Pi4J
		.newAutoContext()
		.digitalInput()
		.create(17);

	@Switch(name = "Armed")
	State<Boolean> armed;

	@Sampling(every = "1s")
	@BinarySensor(name = "Motion")
	boolean motion() {
		return pin.isHigh();
	}

	@Computing
	@BinarySensor(name = "Alarm")
	boolean alarm() {
		return armed.get() && motion();
	}
}
```

That is all. Home Assistant finds the device by itself and shows its entities:

![Motion Alarm in Home Assistant](docs/pictures/motion-alarm-home-assistant.png)

- **Armed** is a switch that you can flip in Home Assistant. It keeps its value after a restart.
- **Motion** is a sensor, read from the pin every second.
- **Alarm** turns on when the device is armed and there is motion. It is computed again when one of
  them changes, and nobody has to call it.

Every device also gets a **Rejected command** event. It says which command the device refused, and
why.

There is no MQTT code, no JSON and no configuration of the entities in Home Assistant. More devices
are in [examples](examples/README.md).

## Copyright

Copyright 2026 Bartosz Firyn

Licensed under the [Apache License, Version 2.0](LICENSE).
