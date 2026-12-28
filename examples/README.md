# examples

Small devices that show how to build Home Assistant devices with the Home Assistant extension
(`quarkus-home-assistant`): a system monitor, a garden lamp, a thermostat, a leak guard and a
greenhouse. All five run in one application.

The smallest one, [hello-world](hello-world), is a separate application with one device and one
sensor. It is the "Hello world!" example from the main README.

## Running the examples

```bash
mvn -pl examples -am install -DskipTests
```

```bash
mvn -pl examples quarkus:dev
```

The "Hello world!" device alone:

```bash
mvn -pl examples/hello-world -am install -DskipTests
```

```bash
mvn -pl examples/hello-world quarkus:dev
```

The [laptop](laptop) is a separate application too. It is a device with the battery, uptime, load
and free memory of the computer it runs on, with a battery icon in Home Assistant. It reads the
files of Linux, so it works only there. Build all modules first, then run it:

```bash
mvn install -DskipTests
```

```bash
mvn -pl examples/laptop quarkus:dev
```

In dev mode Dev Services starts Mosquitto in Docker, so no broker is needed.

```bash
mvn -pl examples -am test
```
