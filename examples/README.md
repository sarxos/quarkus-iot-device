# examples

Small devices that show how to build Home Assistant devices with the Home Assistant extension
(`quarkus-home-assistant`): a system monitor, a garden lamp, a thermostat, a leak guard and a
greenhouse. All five run in one application.

## Running the examples

```bash
mvn -pl examples -am install -DskipTests
```

```bash
mvn -pl examples quarkus:dev
```

In dev mode Dev Services starts Mosquitto in Docker, so no broker is needed.

```bash
mvn -pl examples -am test
```
