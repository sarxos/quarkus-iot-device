# C2-01 Energy Cost

On the C1 level, sensors read their values from somewhere. In this example we build a sensor that
computes its value from other entities. The device is a calculator, which shows how much an old
fridge or a heater costs us every month.

![Energy Cost in Home Assistant](src/etc/resources/home-assistant-device.png)

What one needs to know before:

* How to declare a number. This is explained in [C0-03-hello-number](../C0-03-hello-number).
* How to test a device with `DeviceProbe`. This is explained in
  [C1-01-system-monitor](../C1-01-system-monitor).

What we will learn:

* How to compute the value of a sensor from other entities.
* When such a value is computed again.
* How to test commands sent to a device.

## Step 1 - Running the Example

We start the example in dev mode.

```bash
mvn -f examples/C2-01-energy-cost/pom.xml quarkus:dev
```

Then we open the panel at <http://localhost:8080/q/ha/>. The device has three numbers, which we can
change, and one sensor, which is read only.

![The calculator in the panel](src/etc/resources/panel.png)

Something with a power of 100 W, which works 8 hours a day, costs 7.2 EUR a month. Let us change
**Power** to 200. The value of **Monthly cost** changes to 14.4 at once.

## Step 2 - Reading the Code

The whole device is one class,
[EnergyCost.java](src/main/java/com/github/sarxos/ha/examples/energycost/EnergyCost.java). It begins
with three numbers, and this is one of them.

```java
@Numeric(
  name = "Hours per day",
  unit = "h",
  min = 0,
  max = 24,
  step = 0.5,
  initial = 8,
  mode = SLIDER,
  icon = "mdi:clock-outline")
State<Double> hoursPerDay;
```

The only new property is `mode`. It defines how Home Assistant displays the number, and `SLIDER`
means that we can set it with a slider. The panel always shows a text field.

The cost is computed by a method.

```java
@Computing
@Sensor(
  name = "Monthly cost",
  unit = "EUR",
  icon = "mdi:cash-multiple")
double monthlyCost() {

  final var kilowatts = power.get() / WATTS_IN_KILOWATT;
  final var hours = hoursPerDay.get() * DAYS_IN_MONTH;
  final var energy = kilowatts * hours;
  final var cost = energy * energyPrice.get();

  return round(cost * 100) / 100.0;
}
```

The method takes the values of the three numbers with `get()`, multiplies them, and rounds the
result to two decimal places. This is ordinary Java code. What makes the difference is the
`@Computing` annotation.

## Step 3 - Understanding @Computing

So far, every sensor had the `@Sampling` annotation, and it was read at fixed time intervals. This
is necessary when a value comes from outside, because nobody tells us that it has changed.

Here it is different. The cost depends only on the entities of our device, and the extension knows
when they change. Thus, there is no need to compute it every few seconds. It is enough to do it when
one of the numbers changes.

We do not have to tell the extension which numbers these are. When it calls the method, it notices
which entities are read, and remembers them. If we add another number to the formula, the extension
will notice it too.

A sensor method must have one of these two annotations. Let us remove `@Computing` and refresh the
page. Instead of the panel we see an error.

```
has neither @Sampling nor @Computing, so the framework does not know when to call it.
```

After putting the annotation back and refreshing the page, the calculator works again.

> **What not to do in such a method**
>
> A method with `@Computing` should only read entities and compute. It should not read files, use
> the network or talk to hardware. The extension does not see changes in such places, and thus the
> value would not be updated. For this kind of work we have `@Sampling`.

## Step 4 - Testing the Calculator

The tests are in
[EnergyCostTest.java](src/test/java/com/github/sarxos/ha/examples/energycost/EnergyCostTest.java).
Before each of them, we set the same numbers.

```java
@BeforeEach
void reset() {
  probe
    .accept(POWER, "100")
    .accept(HOURS_PER_DAY, "8")
    .accept(ENERGY_PRICE, "0.30")
    .expect(MONTHLY_COST, 7.2);
}
```

The `accept()` method sends a command to an entity, in the same way as Home Assistant does, and
checks that the device accepted it. Commands are sent as text, and this is why the numbers are in
quotation marks.

Then, each test changes one number and checks the cost.

```java
@Test
void test_costFollowsPower() {
  probe
    .accept(POWER, "200")
    .expect(MONTHLY_COST, 14.4);
}
```

There is no `advance()` here, because a computed sensor does not wait for time to pass.

The last test checks that the cost itself cannot be changed.

```java
@Test
void test_refusesCommandToCost() {
  probe
    .reject(MONTHLY_COST, "1")
    .expect(MONTHLY_COST, 7.2);
}
```

The `reject()` method is the opposite of `accept()`. It sends a command and checks that the device
refused it.

We run the tests with the following command.

```bash
mvn -f examples/C2-01-energy-cost/pom.xml test
```

## Step 5 - Connecting to Home Assistant

We stop the application with the `q` key, build it and start it with the address of the MQTT broker
used by Home Assistant.

```bash
mvn -f examples/C2-01-energy-cost/pom.xml package
```

```bash
java -Dmp.messaging.connector.smallrye-mqtt.host=192.168.1.10 -jar examples/C2-01-energy-cost/target/quarkus-app/quarkus-run.jar
```

**Energy Cost** is visible under **Settings > Devices & services > MQTT**. When we change a number
there, the cost follows it in the same way as in the panel.

## Exercise

Add a sensor called **Yearly cost**. It should have the `@Computing` annotation and return
`monthlyCost() * 12`. When **Power** is changed, both costs should change, because one computed
sensor can use another.

## Summary

We have built a sensor that computes its value from other entities. The `@Computing` annotation is
for values which depend on the device itself, and `@Sampling` is for values which come from
outside.

In the next example, [C2-02-night-light](../C2-02-night-light), we will write code that reacts when
a switch is turned on or off.
