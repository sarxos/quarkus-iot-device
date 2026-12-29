# C3-01 Leak Guard

On the C3 level we build devices that have to be safe. The first one protects a house from water.
When there is water on the floor, it closes the valve, and it does not let anyone open it until the
floor is dry.

![Leak Guardian in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to react to a change, and how to use `set()`. This is explained in
  [C2-03-garden-lamp](../C2-03-garden-lamp).
* What value a sensor has before the first reading. This is explained in
  [C2-04-greenhouse](../C2-04-greenhouse).

What we will learn:

* How to write a rule which a device must never break.
* How to refuse a command, and how to tell the user why.
* How to simulate a reading of a sensor.
* How to test what happens after a restart.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C3-01-leak-guard/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/> and turn on the **Water supply**. ON means
that the valve is open and the water flows. The **Leak** sensor is OFF, because the floor is dry.

## Step 2 - Simulating a Leak

The probe on the floor is simulated, and it is always dry. We do not have to change the code to see
a leak. In [application.properties](src/main/resources/application.properties) there is the
following setting.

```properties
%dev.quarkus.iot-device.overrides.enabled = true
```

It allows us to replace the reading of a sensor with our own value. We send this value to the MQTT
broker, which was started together with the application. In another terminal, we run the following
command.

```bash
docker exec $(docker ps -q -f ancestor=eclipse-mosquitto:2.0.15) mosquitto_pub -t home/leak_guardian/leak/set -m ON
```

The sensor is ON, and the valve has been closed at once.

![The leak in the panel](src/etc/resources/panel.png)

Let us try to turn on the water supply now. The switch stays OFF, and the panel explains why.

![The refused command](src/etc/resources/panel-rejected.png)

An empty message, sent with `-n`, removes our value, and the sensor shows the reading of the probe
again.

```bash
docker exec $(docker ps -q -f ancestor=eclipse-mosquitto:2.0.15) mosquitto_pub -t home/leak_guardian/leak/set -n
```

The floor is dry, but the valve is still closed. It has to be opened by a person, who has checked
what happened.

## Step 3 - Describing the Device

The device is described by the class
[LeakGuard.java](src/main/java/com/github/sarxos/ha/examples/leakguard/LeakGuard.java). It has a
sensor and a switch.

```java
@Sampling(every = "1s")
@BinarySensor(
  name = "Leak",
  deviceClass = MOISTURE)
State<Boolean> leak = Source.of(MoistureProbe::isWet);
```

```java
@Transient(why = "The valve must stay closed after a restart until a human checks for a leak")
@Switch(name = "Water supply")
State<Boolean> waterSupply;
```

The `MOISTURE` device class makes Home Assistant display **Wet** and **Dry** instead of ON and OFF.

The switch is `@Transient`, so after a restart it has its initial value, which is OFF. The `why`
property does not change anything in the way the device works. It is a note for a person who will
read the code and wonder whether the annotation can be removed.

## Step 4 - Writing the Rule

The most important part of the device is the following method.

```java
@AssertTrue(
  message = """
    Water supply must stay closed while a leak is detected. \
    Remove the water and dry the leak probe, then open the water supply again.""")
boolean isClosedDuringLeak() {
```

`@AssertTrue` means that this method must always return `true`. Before the extension accepts a
command, it checks what the device would look like after it. If the method returned `false`, the
command is refused, and the device stays as it was. The person who sent the command gets the text
from `message`, and thus it should say what to do next.

The method itself is simple.

```java
final var leaking = isTrue(leak.get());

if (!leaking) {
  return true;
}

final var open = waterSupply.get();

return !open;
```

Without a leak, everything is allowed. During a leak, the valve must not be open. The `isTrue()`
method comes from Apache Commons Lang, and it returns `false` for `null`. We need it, because the
rule is also checked at the start, when the probe has not been read yet.

It does not matter whether the command comes from Home Assistant, from the panel or from an
automation. The rule is in the device, and nobody can go around it.

> **Bean Validation**
>
> `@AssertTrue` is not a part of the extension. It comes from Jakarta Validation, a standard way to
> describe what is correct in Java. There are many similar annotations, for example `@Min` and
> `@NotNull`. More about them can be found in the [validation
> guide](https://quarkus.io/guides/validation).

## Step 5 - Closing the Valve

A rule can only refuse. It does not close the valve that is already open, and this is why we need an
observer. It is in the class
[LeakController.java](src/main/java/com/github/sarxos/ha/examples/leakguard/LeakController.java).

```java
void onLeak(@Observes @Entity(LEAK) final Changed<Boolean> change) {

  final var leaking = change.newValue();

  if (!leaking) {
    Log.info("No leak, the water supply may be opened");
    return;
  }

  Log.warn("Leak detected, closing the water supply");

  device.closeWaterSupply();
}
```

When the leak appears, the valve is closed. When the leak disappears, we only write to the log.

The rule and the observer work together. The observer closes the valve, and the rule does not let
anyone open it too early.

## Step 6 - Testing the Safety

The tests are in
[LeakGuardTest.java](src/test/java/com/github/sarxos/ha/examples/leakguard/LeakGuardTest.java).
This one checks the rule.

```java
@Test
void test_refusesToOpenWaterSupplyDuringLeak() {
  probe
    .hold(LEAK, true)
    .reject(WATER_SUPPLY, "ON")
    .expect(WATER_SUPPLY, false);
}
```

There is one more thing worth testing. If the water was flowing before a restart, the broker still
remembers it, but the valve has to stay closed. This is checked in
[LeakGuardRestartTest.java](src/test/java/com/github/sarxos/ha/examples/leakguard/LeakGuardRestartTest.java).

```java
@QuarkusTest
@TestProfile(RestartProfile.class)
class LeakGuardRestartTest {
```

```java
@Test
void test_waterSupplyStaysClosedAfterRestart() {
  probe
    .restore(WATER_SUPPLY, "ON")
    .expect(WATER_SUPPLY, false);
}
```

With `RestartProfile`, the application starts as if it had been restarted. The `restore()` method
delivers the value remembered by the broker.

We run the tests with the following command.

```bash
mvn -f examples/C3-01-leak-guard/pom.xml test
```

## Step 7 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C3-01-leak-guard/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C3-01-leak-guard/target/quarkus-app/quarkus-run.jar
```

**Leak Guardian** is visible under **Settings > Devices & services > MQTT**. When a command is
refused, the reason can be found in the **Rejected command** entity.

A leak cannot be simulated here. The setting from step 2 has the `%dev` prefix, so it works only in
dev mode. In a real house, nobody should be able to hide a real leak.

## Exercise

Add a switch called **Holiday** and a second rule. When we are on holiday, the water supply must
stay closed. The message should say it clearly.

Then check what happens when we turn on **Holiday** while the water is flowing. The rule joins two
switches, and thus it can refuse a command to either of them.

## Summary

We have built a device that keeps its own rules. `@AssertTrue` describes what must always be true,
the extension refuses every command that would break it, and an observer reacts when something bad
happens.

In the next example, [C3-02-irrigation](../C3-02-irrigation), we will write a rule for two valves
that must never be open at the same time.
