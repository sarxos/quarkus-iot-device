# Example 1: System monitor

Package `com.github.sarxos.ha.examples.monitor`.

The smallest useful device: two read-only sensors, uptime and free memory, which the framework
reads from a bean. It shows how a device is declared and how values reach Home Assistant.

## What you will learn

- how a Java class becomes a Home Assistant device,
- how a field becomes a sensor, and how its annotation decides what Home Assistant displays,
- how a sensor takes its values from a bean, every period (sampling entity),
- how ticks drive the sampling instead of timers,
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
		stateClass = TOTAL_INCREASING,
		every = "1s")
	State<Long> uptime = Sample.of(SystemInfo::uptime);

	@Sensor(
		name = "Free memory",
		unit = "MiB",
		deviceClass = DATA_SIZE,
		stateClass = MEASUREMENT,
		every = "10s")
	State<Long> freeMemory = Sample.of(SystemInfo::freeMemory);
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
  qualifiers, and Quarkus injects every field that has a qualifier. A field with `Sample.of(...)`
  is the exception: the framework puts the state into it at start, see below.
- `@Sensor` makes a read-only entity. Home Assistant shows it, draws its history, and cannot change
  it.
- `deviceClass` tells Home Assistant what the number means. `DURATION` lets it show `3 h 25 min`
  instead of `12300 s`, `DATA_SIZE` lets it convert between MiB and GiB.
- `stateClass` decides long-term statistics. `MEASUREMENT` is a value that goes up and down.
  `TOTAL_INCREASING` is a counter that only grows and may drop to zero when it restarts, which is
  exactly what uptime does.
- The field names give the entity identifiers: `uptime` and `free_memory`.
- `every` and `Sample.of(...)` say where the values come from and how often. The next section
  explains them.

The device has no logic. It only says what exists and where the values come from.

## Where the values come from

[`SystemInfo`](../src/main/java/com/github/sarxos/ha/examples/monitor/SystemInfo.java) is a plain
bean that reads the running application:

```java
@Singleton
public class SystemInfo {

	@Inject
	TimeService time;

	private Instant startedAt;

	@PostConstruct
	void rememberStart() {
		startedAt = time.now();
	}

	public long uptime() {
		return Duration
			.between(startedAt, time.now())
			.toSeconds();
	}

	public long freeMemory() {
		...
	}
}
```

Both sensors of the device are **sampling entities**. `Sample.of(SystemInfo::uptime)` says that
the values come from the `uptime()` method of the `SystemInfo` bean. `every = "1s"` says how often.
At start the framework puts a real `State` into the field. Then, every period, it takes the
`SystemInfo` bean from CDI, calls the method and sets the result. No code of the application sets
the sensors.

`SystemInfo::uptime` is a method reference without an object, so the device does not inject
`SystemInfo`. The framework gives the object. In the next examples the same form reads hardware,
and CDI decides whether it is a simulator or a real probe.

Uptime is computed from `TimeService`, never from `Instant.now()`. Tests replace the clock, so the
uptime in a test is exact.

The periods run on ticks. The framework fires a `Tick` event once per `ha.tick.period`, one second
by default, and samples every entity whose period is due. Free memory does not need to be read every
second, so `every = "10s"` reads it on every tenth tick. Every entity is also sampled on the first
tick, so Home Assistant does not wait ten seconds for the first value. Ticks, instead of
`@Scheduled` methods, matter for one reason: tests fire ticks themselves, so they control time
completely.

Each sample is a plain `set` on the entity. The framework compares the new value with the old one,
and when they differ it fires a `Changed` event. The MQTT transport observes that event and
publishes the value. The same value twice publishes nothing.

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
- Add a third sensor, for example the number of threads. Add a method `int threads()` to
  `SystemInfo` that returns `Thread.activeCount()`, and a field
  `State<Integer> threads = Sample.of(SystemInfo::threads)` with `stateClass = MEASUREMENT` and
  `every = "5s"`. It appears in Home Assistant after a restart, without any other change.

Next: [Example 2, Garden lamp](02-garden-lamp.md).
