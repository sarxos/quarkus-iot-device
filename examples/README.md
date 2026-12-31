# Examples

21 small applications that teach you to write IoT devices with Quarkus, one step at a time. Each one
is complete, runs without any special hardware and has its own README that walks you through the
code.

Never wrote a device before? Start with [C0-01-hello-world](C0-01-hello-world) and follow the
numbers.

## How to Read a Name

```
C2-03-garden-lamp
|  |  |
|  |  +-- what you build
|  +----- number of the example within its level
+-------- complexity level, from C0 to C5
```

### C Is for Complexity

The level says how many ideas you need to hold in your head at the same time. It does not say how
long the code is.

| Level | What it means | You need to know | Afterwards you can |
| --- | --- | --- | --- |
| **C0** | One class with one entity | Basic Java | Write a device and control it from Home Assistant |
| **C1** | Reading data | C0 | Show anything that Java can measure |
| **C2** | Reacting and controlling hardware | C1 | Make the device do something when a value changes |
| **C3** | Safety and failures | C2 | Refuse dangerous commands and survive a broken sensor |
| **C4** | Logic that remembers | C3 | Write a device with phases, times and failures, and test it without hardware |
| **C5** | Complete applications | C4 | Build a real thing, with a web page, a login and more devices |

### How the Numbers Work

Numbers start from 01 in every level. Read the levels in order, and the numbers in order within a
level: `C0-01`, `C0-02`, `C0-03`, `C1-01` and so on.

An example uses only what the earlier ones explained, plus the few new things listed at the top of
its README. So when something looks unfamiliar, it is either explained right there, or one of the
earlier examples has it. The [index of concepts](#where-is-it-explained) tells you which one.

## Where to Start

- **You are new here.** Start with [C0-01](C0-01-hello-world) and go one by one. The first three
  take a few minutes each.
- **You know Quarkus.** Read them in the same order, but skip the boxes that start with
  **Quarkus**. They explain things you already know.
- **You look for one thing.** Use the [index of concepts](#where-is-it-explained).

## The Path

### C0 - One Class, One Entity

| Example | What you build | What is new |
| --- | --- | --- |
| [C0-01-hello-world](C0-01-hello-world) | A sensor with the load of your computer | `@HaDevice`, `@Sensor`, `@Sampling`, dev mode |
| [C0-02-hello-switch](C0-02-hello-switch) | A switch that Home Assistant can flip | `@Switch`, `State`, values that survive a restart |
| [C0-03-hello-number](C0-03-hello-number) | A number that Home Assistant can set | `@Numeric`, ranges, refused commands, configuration |

### C1 - Reading Data

| Example | What you build | What is new |
| --- | --- | --- |
| [C1-01-system-monitor](C1-01-system-monitor) | Uptime and free memory of the application | `Source.of`, beans, device and state classes, tests |
| [C1-02-laptop](C1-02-laptop) | Battery, load and memory of a laptop | `@BinarySensor`, icons, configuration of a bean |
| [C1-03-multiple-devices](C1-03-multiple-devices) | A processor and a disk in one application | More than one device, identifiers |
| [C1-04-diagnostics](C1-04-diagnostics) | A smart plug that reports its own health | `Diagnostics`, entities from an interface |

### C2 - Reacting and Controlling Hardware

| Example | What you build | What is new |
| --- | --- | --- |
| [C2-01-energy-cost](C2-01-energy-cost) | A calculator of the monthly cost of energy | `@Computing` |
| [C2-02-night-light](C2-02-night-light) | A light that says good night in the log | `Changed`, `@Observes`, `@Entity`, generated constants |
| [C2-03-garden-lamp](C2-03-garden-lamp) | A lamp on a relay that switches off by itself | Hardware behind an interface, `Tick`, `age()`, `@Transient` |
| [C2-04-greenhouse](C2-04-greenhouse) | A greenhouse whose fan starts in the heat | Reacting to a reading, hysteresis |
| [C2-05-room-climate](C2-05-room-climate) | A bathroom and a cellar with the same sensors | Own mixin, one interface for many devices |

### C3 - Safety and Failures

| Example | What you build | What is new |
| --- | --- | --- |
| [C3-01-leak-guard](C3-01-leak-guard) | A valve that closes when the floor is wet | `@AssertTrue`, refusing a command with a reason |
| [C3-02-irrigation](C3-02-irrigation) | Two garden valves that never open together | A rule between two entities, a time limit |
| [C3-03-freezer-alarm](C3-03-freezer-alarm) | An alarm that also notices its own broken probe | Failing sensors, overriding a sensor |

### C4 - Logic That Remembers

| Example | What you build | What is new |
| --- | --- | --- |
| [C4-01-thermostat](C4-01-thermostat) | A thermostat with a comfort and an eco temperature | `@Reducer`, `@When`, sealed types |
| [C4-02-washing-machine](C4-02-washing-machine) | A device that knows when the laundry is ready | Time and data in the state |
| [C4-03-tank-pump](C4-03-tank-pump) | A pump with a limit of the run time | Commands checked by the logic, a failure state |

### C5 - Complete Applications

| Example | What you build | What is new |
| --- | --- | --- |
| [C5-01-barrel-guardian](C5-01-barrel-guardian) | A guard of a barrel with a pump | Own web page, WebSocket, login, production |
| [C5-02-weather-station](C5-02-weather-station) | A weather station without any hardware | Data from the internet, REST, work without a network |
| [C5-03-solar-home](C5-03-solar-home) | Solar panels, a battery and a water heater | Devices that work together |

## Running the Examples

You need:

- JDK 25,
- [Maven](https://maven.apache.org) 3.9 or newer,
- [Docker](https://www.docker.com), which runs an MQTT broker for you in dev mode.

First build everything once, in the main directory of the repository:

```bash
mvn install -DskipTests
```

Then start any example. Only the name of the directory changes:

```bash
mvn -f examples/C0-01-hello-world/pom.xml quarkus:dev
```

Open <http://localhost:8080/q/ha/>. It is a panel with all entities of the device. It works without
Home Assistant. Press `q` in the terminal to stop the application.

### Two Examples at Once

Give the second one another port:

```bash
mvn -f examples/C0-02-hello-switch/pom.xml quarkus:dev -Dquarkus.http.port=8081
```

It finds the MQTT broker that the first one started, and uses it too.

### With Your Home Assistant

Home Assistant must have the [MQTT integration](https://www.home-assistant.io/integrations/mqtt/),
and the application must use the same broker. Build the example:

```bash
mvn -f examples/C0-01-hello-world/pom.xml package
```

Then run it with the address of your broker:

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C0-01-hello-world/target/quarkus-app/quarkus-run.jar
```

The device shows up in Home Assistant by itself, under **Settings > Devices & services > MQTT**.

When the broker needs a password, do not put it in the command. Create the file
`config/application.properties` in the directory from which you start the application. Quarkus reads
it by itself, and git ignores it in this repository:

```properties
mp.messaging.connector.smallrye-mqtt.host = 192.168.1.10
mp.messaging.connector.smallrye-mqtt.username = my-user
mp.messaging.connector.smallrye-mqtt.password = my-password
```

### Without Building

Some of the examples are already built and wait in the
[examples-latest](https://github.com/sarxos/quarkus-iot-device/releases/tag/examples-latest) release.
There are three packages of each one.

| Package | Where it runs |
| --- | --- |
| `linux-arm64` | Raspberry Pi with a 64-bit system, Raspberry Pi OS 12 or newer |
| `linux-x64` | A laptop, a server or another computer with an Intel or AMD processor |
| `java` | Any computer with Java 25 |

The first two are native executables, so they do not need Java. We download a package and unpack it
on the device.

```bash
curl -LO https://github.com/sarxos/quarkus-iot-device/releases/download/examples-latest/C0-01-hello-world-linux-arm64.tar.gz
```

```bash
tar -xf C0-01-hello-world-linux-arm64.tar.gz
```

The `README.txt` inside says how to set the address of the MQTT broker and how to start the
application.

## Where Is It Explained

| Concept | Example |
| --- | --- |
| Alarm when a sensor does not answer | [C3-03](C3-03-freezer-alarm) |
| Binary sensor, `@BinarySensor` | [C1-02](C1-02-laptop) |
| Calling a web service | [C5-02](C5-02-weather-station) |
| Computed sensor, `@Computing` | [C2-01](C2-01-energy-cost) |
| Configuration, `application.properties` | [C0-03](C0-03-hello-number), [C1-02](C1-02-laptop) |
| Device, `@HaDevice` | [C0-01](C0-01-hello-world) |
| Devices that work together | [C5-03](C5-03-solar-home) |
| Diagnostic sensors, `Diagnostics` | [C1-04](C1-04-diagnostics) |
| Entities from an interface | [C1-04](C1-04-diagnostics), [C2-05](C2-05-room-climate) |
| Generated constants, `...Meta.Entities` | [C2-02](C2-02-night-light) |
| Hardware and its simulator | [C2-03](C2-03-garden-lamp) |
| Hysteresis | [C2-04](C2-04-greenhouse) |
| Login | [C5-01](C5-01-barrel-guardian) |
| Many devices in one application | [C1-03](C1-03-multiple-devices) |
| Mixin of your own | [C2-05](C2-05-room-climate) |
| Number to set, `@Numeric` | [C0-03](C0-03-hello-number) |
| Overriding a sensor for a trial | [C3-03](C3-03-freezer-alarm) |
| Reacting to a change, `Changed` | [C2-02](C2-02-night-light) |
| Reading a bean, `Source.of` | [C1-01](C1-01-system-monitor) |
| Reducer, `@Reducer` and `@When` | [C4-01](C4-01-thermostat) |
| Refused commands | [C0-03](C0-03-hello-number), [C3-01](C3-01-leak-guard), [C4-03](C4-03-tank-pump) |
| Restart, what comes back and what does not | [C0-02](C0-02-hello-switch), [C2-03](C2-03-garden-lamp) |
| Safety rule, `@AssertTrue` | [C3-01](C3-01-leak-guard) |
| Sensor, `@Sensor` and `@Sampling` | [C0-01](C0-01-hello-world) |
| Switch, `@Switch` | [C0-02](C0-02-hello-switch) |
| Testing a device, `DeviceProbe` | [C1-01](C1-01-system-monitor) |
| Testing the logic alone | [C4-01](C4-01-thermostat) |
| Time limits, `Tick` and `age()` | [C2-03](C2-03-garden-lamp) |
| Web page of your own | [C5-01](C5-01-barrel-guardian), [C5-02](C5-02-weather-station) |

## What Is Inside an Example

```
C2-03-garden-lamp
|-- README.md             the guide, start here
|-- pom.xml               dependencies of the application
`-- src
    |-- main/java         the device
    |-- main/resources    configuration, and web pages in C5
    |-- test/java         tests
    `-- etc/resources     pictures and other files for the guide
```

The parts of the build that are the same everywhere are in [pom.xml](pom.xml), one level up.

## Adding an Example

1. Choose the level by the hardest idea that the reader has to understand.
2. Take the next free number in this level. Never renumber the existing examples, because links lead
   to them.
3. Use the same name for the directory, for the `artifactId` and in the list of modules in
   [pom.xml](pom.xml). The package has no number, for example
   `com.github.sarxos.ha.examples.gardenlamp`.
4. Give it a unique `quarkus.application.name`. The application uses it as its name on the MQTT
   broker, and two applications with one name disconnect each other.
5. Explain in the README only what is new, and link to the earlier examples for the rest.
6. Add it to [the path](#the-path) and to [the index](#where-is-it-explained) on this page.
7. Add it to the list in [publish-example.yml](../.github/workflows/publish-example.yml), so it can be
   published as a ready package. The build fails when it is missing there.
