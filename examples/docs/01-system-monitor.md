# Example 1: System monitor

Package `com.github.sarxos.ha.examples.monitor`.

The smallest useful device: two read-only sensors, uptime and free memory, updated by the
application. It shows how a device is declared and how values reach Home Assistant.

## What you will learn

- how a Java class becomes a Home Assistant device,
- how a field becomes a sensor, and how its annotation decides what Home Assistant displays,
- how periodic work runs on ticks instead of timers,
- how to do slow work only every few ticks,
- how a test moves time.

## The device

[`SystemMonitor`](../src/main/java/com/github/sarxos/ha/examples/monitor/SystemMonitor.java)
declares the device and nothing else:

```java
@HaDevice(
	id = "system_monitor",
	name = "System monitor",
	manufacturer = "ha-examples",
	model = "Example 1")
public class SystemMonitor {

	@Sensor(
		name = "Uptime",
		unit = "s",
		deviceClass = DURATION,
		stateClass = TOTAL_INCREASING)
	State<Long> uptime;

	@Sensor(
		name = "Free memory",
		unit = "MiB",
		deviceClass = DATA_SIZE,
		stateClass = MEASUREMENT)
	State<Long> freeMemory;
}
```

Line by line:

- `@HaDevice` makes the class a device. `id` goes into topics and unique identifiers, so it must
  not change once Home Assistant knows the device. `name`, `manufacturer` and `model` are only
  visible in the device page of Home Assistant.
- `@HaDevice` is the only annotation the class needs. The extension makes the class a
  `@Singleton` bean, because the framework reads the fields directly, so there must be one instance
  without a proxy. It also makes the class `@Eager`, so the device is created when the application
  starts. Otherwise it would be created on first use, and its entities would be missing from the
  discovery sent at start.
- Each `State<T>` field with an entity annotation is one entity. The framework creates the `State`
  object, so the field is never `null`. There is no `@Inject`: the entity annotations are CDI
  qualifiers, and Quarkus injects every field that has a qualifier.
- `@Sensor` makes a read-only entity. Home Assistant shows it, draws its history, and cannot change
  it.
- `deviceClass` tells Home Assistant what the number means. `DURATION` lets it show `3 h 25 min`
  instead of `12300 s`, `DATA_SIZE` lets it convert between MiB and GiB.
- `stateClass` decides long-term statistics. `MEASUREMENT` is a value that goes up and down.
  `TOTAL_INCREASING` is a counter that only grows and may drop to zero when it restarts, which is
  exactly what uptime does.
- The field names give the entity identifiers: `uptime` and `free_memory`.

The device has no logic. It only says what exists.

## The sampler

[`SystemSampler`](../src/main/java/com/github/sarxos/ha/examples/monitor/SystemSampler.java)
writes the values:

```java
void sample(@Observes final Tick tick) {

	sampleUptime(tick);

	if (tick.every(MEMORY_INTERVAL)) {
		sampleFreeMemory();
	}
}
```

The framework fires a `Tick` event once per `ha.tick.period`, one second by default. Any bean can
observe it. Observing ticks, instead of declaring `@Scheduled` methods, matters for one reason:
tests fire ticks themselves, so they control time completely.

Uptime changes every second, so it is written on every tick. It is computed from the time of the
tick and the time of start, both from `TimeService`, never from `Instant.now()`:

```java
@PostConstruct
void rememberStart() {
	startedAt = time.now();
}

private void sampleUptime(final Tick tick) {

	final var uptime = Duration
		.between(startedAt, tick.at())
		.toSeconds();

	device.uptime.set(uptime);
}
```

Free memory does not need to be sampled every second. `tick.every(Duration.ofSeconds(10))` is true
on every tenth tick, so the memory is read once every ten seconds.

`device.uptime.set(uptime)` is all it takes to publish. The framework compares the new value with
the old one, and when they differ it fires a `Changed` event. The MQTT transport observes that
event and publishes the value. Setting the same value twice publishes nothing.

## What Home Assistant receives

At start, discovery for each entity (retained):

```
homeassistant/sensor/system_monitor/uptime/config
{
  "name": "Uptime",
  "unique_id": "system_monitor_uptime",
  "state_topic": "home/system_monitor/uptime/state",
  "availability_topic": "home/ha-examples/availability",
  "unit_of_measurement": "s",
  "device_class": "duration",
  "state_class": "total_increasing",
  "device": { "identifiers": ["system_monitor"], "name": "System monitor", ... }
}
```

Then, on every change, the value alone (retained):

```
home/system_monitor/uptime/state       42
home/system_monitor/free_memory/state  187
```

Home Assistant creates the device "System monitor" with two sensors, and shows them as
unavailable whenever the availability topic says `offline`.

## The test

[`SystemMonitorTest`](../src/test/java/com/github/sarxos/ha/examples/monitor/SystemMonitorTest.java):

```java
@Test
void test_uptimeGrowsWithTime() {

	probe.tick();

	final long before = probe.get(UPTIME);

	probe
		.advance(ofSeconds(10))
		.expect(UPTIME, before + 10);
}
```

`UPTIME` is a constant of `SystemMonitorMeta.Entities`, which the annotation processor generates
from the device class. Its value is the entity identifier `"uptime"`. A typo in the name is a
compilation error. See [Device metamodel](../../docs/metamodel.md).

`advance(ofSeconds(10))` moves the test clock one second and fires one tick, ten times. The uptime
grows by exactly ten. Nothing sleeps, so the test takes milliseconds and never flickers.

## Try it

- Change `ha.tick.period` to `5s` and watch the uptime jump by five.
- Add a third sensor, for example the number of threads from `Thread.activeCount()`, as a
  `State<Integer>` field with `stateClass = MEASUREMENT`, and set it in `sample`. It appears in
  Home Assistant after a restart, without any other change.

Next: [Example 2, Garden lamp](02-garden-lamp.md).
