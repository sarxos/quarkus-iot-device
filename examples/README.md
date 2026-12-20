# examples

Small devices that show how to build Home Assistant devices with the Home Assistant extension
(`quarkus-home-assistant`). Each example covers one use case and is documented step by step. Read
them in order: every example builds on the ideas of the previous one.

| # | Example | What it shows |
|---|---------|---------------|
| 1 | [System monitor](docs/01-system-monitor.md) | Declaring a device, read-only sensors sampled from a bean (sampling entity), ticks, sampling at a slower rate |
| 2 | [Garden lamp](docs/02-garden-lamp.md) | Switches and numbers controlled from Home Assistant, reacting to changes, hardware behind an interface, timers without timers |
| 3 | [Thermostat](docs/03-thermostat.md) | All four entity kinds, logic as a pure function, rules spanning several entities |
| 4 | [Leak guard](docs/04-leak-guard.md) | Hardware read by the framework (sampling entity), safety interlocks: reacting at once and refusing dangerous commands |
| 5 | [Greenhouse](docs/05-greenhouse.md) | Sensor methods called by the framework, instead of fields set by code |

The `apps/beczkochron` module is a complete application built the same way, with a state machine,
a web UI and more tests. Look at it after the examples.

## How the system works

### The idea

You describe a device as a plain Java class. The fields of the class are its entities: what Home
Assistant shows and what it may change. Everything else is done by the framework:

- it announces the device and its entities to Home Assistant (MQTT discovery),
- it publishes every change of a value,
- it receives commands from Home Assistant, checks them and applies them,
- it restores numbers set in Home Assistant after a restart,
- it tells Home Assistant when the application goes offline.

Your code only reads and writes fields, and reacts to changes.

```java
@HaDevice(id = "garden_lamp", name = "Garden lamp")
public class GardenLamp {

	@Switch(name = "Lamp")
	State<Boolean> lamp;
}
```

This class is a complete device. Home Assistant shows a "Garden lamp" device with a "Lamp" toggle.

### Devices and entities

A device is a class annotated with `@HaDevice`. At build time the extension adds two annotations
to every device class, so you do not write them:

- `@Singleton` - there is one instance of the device, and it is not hidden behind a proxy, because
  the framework reads its fields directly. The extension adds it only when the class declares no
  scope. Do not declare another scope.
- `@Eager` (CDI 5) - the container creates the device at start, before any observer of the start
  event, although nothing injects it. The entities of a device exist only after the device is
  created, and they must exist before the validation and the discovery at start.

An entity is a `State<T>` field with one of four annotations. The annotations are CDI qualifiers,
and Quarkus injects every field that has a qualifier, so `@Inject` is not needed. Each annotation
maps to one Home Assistant component:

| Annotation | Component | Who writes it | Typical value | Example |
|------------|-----------|---------------|---------------|---------|
| `@Sensor` | `sensor` | the application | `Double`, `Long`, `String` | temperature, uptime |
| `@BinarySensor` | `binary_sensor` | the application | `Boolean` | leak, heater running |
| `@Switch` | `switch` | Home Assistant and the application | `Boolean` | lamp, valve |
| `@Numeric` | `number` | Home Assistant and the application | `Double`, `Integer` | set point, timeout |

The entity identifier is the field name in snake case: `comfortTemperature` becomes
`comfort_temperature`. The device identifier is `@HaDevice(id)`, or the class name in snake case.

You do not type the entity identifiers as strings. The annotation processor of the extension
generates a metamodel class for every device, with one constant per entity: `ThermostatMeta` has
`ThermostatMeta.Entities.COMFORT_TEMPERATURE` with the value `"comfort_temperature"`. The examples
import the constants statically, so a typo is a compilation error, and the IDE completes the names.
The processor must be listed in `annotationProcessorPaths` of the compiler plugin, as in
[`pom.xml`](pom.xml). See [Device metamodel](../docs/metamodel.md).

`State<T>` has four methods: `get()` and `set(value)` for the value, `id()` for the identifier and
`age()` for the time since the value last changed.

A read-only entity can take its values from hardware without any code that sets it. Its field
declares the source and the period:

```java
@BinarySensor(name = "Leak", every = "1s")
State<Boolean> leak = Sample.of(MoistureProbe::isWet);
```

This is a sampling entity. Every period the framework takes the `MoistureProbe` bean from CDI,
calls `isWet()` and sets the result, so a simulator and real hardware are exchanged without a
change in the device. Examples 1, 3 and 4 show it, and
[Sampling entities](../docs/sampling-entities.md) explains how it works.

A sensor can also be a method with `@Sensor(every = "30s")`. This is a sampling sensor - it samples
the method every period and publishes the result, so no code sets the value. Example 5 shows it.
Use it in mixins and for values that device code does not read. When a rule reads the current
value, use a sampling entity: [Field or Method](../docs/sampling-entities.md#field-or-method).

### Changes

Every time the value of an entity really changes, the framework fires a `Changed<T>` event. Setting
the same value again fires nothing. The event says which entity changed, the old and the new value,
when, and who caused it (`source`): the application itself (`internal`), MQTT, the web UI, the
broker restore at start, or a test.

The event is fired twice:

1. **Synchronously**, to `@Observes` methods. This is where domain logic lives. It runs inside the
   same lock as the change, so it sees consistent values, and anything it sets is part of the same
   step.
2. **Asynchronously**, to `@ObservesAsync` methods. This is where transports live: MQTT and
   WebSocket publish the change without slowing the domain down.

To observe one entity, qualify the observer with `@Entity`:

```java
void onLamp(@Observes @Entity(LAMP) Changed<Boolean> change) { ... }
```

`LAMP` is the constant `GardenLampMeta.Entities.LAMP`, imported statically.

Without the qualifier an observer receives changes of all entities of all devices.

### Device and logic

The logic of a device, that is observers and decisions, may live in the device class or in a
separate bean. Start with one class: the logic sits next to the entities it uses, and there is no
API between two classes. Example 5 does this.

Move the logic to a separate controller bean when one of these is true:

- the decision is worth testing as a pure function, without a device (example 3),
- the logic drives output hardware that the device itself does not need (examples 2 and 4),
- the logic uses entities of more than one device,
- the logic is large, for example a state machine (`apps/beczkochron`).

The device class is also the contract with Home Assistant: its entities give the identifiers,
the discovery and the topics. With a separate controller, a change of the contract and a change
of the behavior are in different files, which helps in a review.

### Time

Domain code never calls `Instant.now()` and never declares its own `@Scheduled` methods. Instead:

- the current time comes from the `TimeService` bean,
- periodic work observes the `Tick` event, fired once per `ha.tick.period` (one second by default),
- `tick.every(Duration)` selects every n-th tick for slower work,
- `state.age()` tells how long a value has been unchanged, which replaces most timers.

Because of this, tests replace the clock and fire ticks themselves: ten minutes of device life pass
in milliseconds, and the result is the same every time.

### Commands

When Home Assistant changes a switch or a number, the value travels as text, for example `ON` or
`21.5`. Before the field changes, the framework:

1. finds the entity, and rejects commands to unknown or read-only entities,
2. parses the text to the field type, and rejects malformed values,
3. checks `@Numeric(min, max)`, and rejects values out of range,
4. applies the value tentatively and validates the whole device with Bean Validation, and rolls
   the value back when any constraint fails,
5. only then fires `Changed`.

A rejected command leaves the value unchanged and publishes the current state again, so the Home
Assistant UI jumps back. The reason is logged and sent to the web UI. Home Assistant gets it too,
as an event of the "Rejected command" entity of the device, see [MQTT](#mqtt).

Your logic therefore never sees an invalid value from outside.

### MQTT

With the default settings, and a device `garden_lamp` with an entity `lamp`, the application uses
these topics:

| Topic | Direction | Content |
|-------|-----------|---------|
| `homeassistant/switch/garden_lamp/lamp/config` | out, retained | discovery: name, device, topics, unit, range |
| `homeassistant/+/+/+/config` | in, at start | retained configs read back to remove orphans, see below |
| `home/garden_lamp/lamp/state` | out, retained | current value, `ON`/`OFF` or a number |
| `home/garden_lamp/lamp/set` | in | commands from Home Assistant |
| `homeassistant/event/garden_lamp/rejected_command/config` | out, retained | discovery of the "Rejected command" event entity |
| `home/garden_lamp/rejected_command/event` | out | an event for each rejected command of the device |
| `home/ha-examples/availability` | out, retained | `online`, or `offline` set by the broker when the application dies |
| `homeassistant/status` | in | Home Assistant restarted, so announce everything again |

State is retained, so the broker remembers the last value. At start the application reads the
retained states back for a few seconds (`ha.mqtt.restore-window`, three seconds by default) and
restores numbers. A threshold set in Home Assistant therefore survives a restart of the
application. Until a device gets its values back, or until the window ends, its commands wait and
then take effect in the order they came, on top of the restored values. Switches are not restored:
they start OFF, because a lamp, a pump or a valve should not switch itself on just because the
application restarted.

Each device has a diagnostic event entity "Rejected command". Each rejected command of the device,
from any source, fires an event with the attributes `entity`, `value`, `source` and `reason`.
Home Assistant shows the time of the last one on the device page and keeps them in the history.
The events are not retained, so an old rejection does not come again after a restart. An
automation can react to them:

```yaml
triggers:
  - trigger: state
    entity_id: event.garden_lamp_rejected_command
    not_from:
      - unavailable
      - unknown
actions:
  - action: notify.notify
    data:
      message: >-
        {{ trigger.to_state.attributes.entity }} =
        {{ trigger.to_state.attributes.value }} rejected -
        {{ trigger.to_state.attributes.reason }}
```

The template reads the attributes from `trigger.to_state`, the state that fired the trigger. The
current state of the entity can already hold the next rejection.

In the same window the application reads back the retained discovery configs. A config that has
the availability topic of this application, but belongs to no entity in the code, is an orphan:
the entity or its device was removed, or the entity changed its type. The application publishes
an empty retained config for it, so Home Assistant removes the entity, and an empty retained
state. A warning in the log lists the removed entities. Set `ha.mqtt.remove-orphans` to `false`
to keep them. The availability topic contains `quarkus.application.name`, so give each
application on the same broker its own name, otherwise one application removes the entities of
the other. After a rename, configs with the old name are not recognized, so entities removed in
the same release must be deleted in Home Assistant by hand. Configs that come after the window,
for example when the broker starts at the same time as the application, are not checked, and the
orphans stay until the next start.

Every minute (`ha.mqtt.heartbeat`) the application publishes availability and all states again,
in case the broker lost them.

### Configuration

| Property | Default | Meaning |
|----------|---------|---------|
| `mp.messaging.connector.smallrye-mqtt.host` | | MQTT broker address |
| `mp.messaging.connector.smallrye-mqtt.port` | `1883` | MQTT broker port |
| `ha.mqtt.root` | `home` | first level of state and command topics |
| `ha.mqtt.discovery-prefix` | `homeassistant` | discovery prefix configured in Home Assistant |
| `ha.mqtt.heartbeat` | `60s` | how often everything is published again |
| `ha.mqtt.restore-window` | `3s` | how long retained states and discovery configs are read back at start |
| `ha.mqtt.remove-orphans` | `true` | remove from Home Assistant the entities that are no longer in the code |
| `ha.tick.period` | `1s` | time between ticks |
| `ha.entities.<entity>.initial` | annotation | initial value of a number, before anything is restored |
| `ha.overrides.enabled` | `false` | let commands hold read-only sensors at a value, for testing without hardware |

Invalid configuration stops the application at start with a sentence saying what to change.

### Testing

`quarkus-home-assistant-testkit` replaces the clock, disables real ticks and connects MQTT to
in-memory channels. A `DeviceProbe` drives one device:

```java
@Inject
DeviceProbe<GardenLamp> probe;

@Test
void test_switchesOffAfterAutoOffTime() {
	probe
		.accept(AUTO_OFF, "5")          // Sends a command that must be accepted.
		.accept(LAMP, "ON")
		.advance(Duration.ofMinutes(5)) // Moves time tick by tick.
		.expect(LAMP, false);           // Checks the value.
}
```

| Method | Does |
|--------|------|
| `accept(entity, text)` | sends a command like Home Assistant, fails when rejected |
| `reject(entity, text)` | sends a command, fails when accepted |
| `hold(entity, value)` | holds a sensor at a value, whatever the application sets |
| `release(entity)` | stops holding |
| `set(entity, value)` | sets a value as an external change |
| `tick()` | moves time one tick period and fires one tick |
| `advance(duration)` | ticks until the duration has passed |
| `expect(entity, value)` | asserts the value, numbers compared by value |

All `@QuarkusTest` classes of a module share one application, so reset the values you rely on in
`@BeforeEach`, and release held sensors in `@AfterEach`.

The test kit turns the restore from the broker off (`ha.mqtt.restore-window=0s`), so commands
take effect at once. Its config has a higher ordinal than `application.properties`, so to test the
restore set the window as a system property, or in a config source with `config_ordinal` above
275.

## Running the examples

All five devices run in one application:

```bash
mvn -pl examples -am install -DskipTests
```

```bash
mvn -pl examples quarkus:dev
```

In dev mode you do not need a broker. Dev Services starts Mosquitto in Docker, on a random port.
The Dev Services page of the Dev UI shows the port. The broker address in
`src/main/resources/application.properties` has the `%prod.` prefix, so it applies only to the
packaged application. To connect dev mode to your own broker, for example the one that Home
Assistant uses, remove the prefix or start with
`-Dmp.messaging.connector.smallrye-mqtt.host=<address>`.

In Home Assistant, with the MQTT integration connected to the same broker, the five devices appear
under Settings, Devices.

Without Home Assistant, watch the traffic with any MQTT client. With the broker from Dev Services,
add `-p <port>` to the commands:

```bash
mosquitto_sub -v -t 'home/#' -t 'homeassistant/#'
```

```bash
mosquitto_pub -t home/garden_lamp/lamp/set -m ON
```

Run the tests with:

```bash
mvn -pl examples -am test
```
