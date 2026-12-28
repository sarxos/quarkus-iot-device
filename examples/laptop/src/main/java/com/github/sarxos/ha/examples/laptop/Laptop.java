package com.github.sarxos.ha.examples.laptop;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.BATTERY_CHARGING;
import static com.github.sarxos.ha.api.SensorDeviceClass.DURATION;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.api.StateClass.TOTAL_INCREASING;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.BinarySensorDeviceClass;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;


/**
 * The laptop this application runs on, as a device in Home Assistant. This class is a good place to
 * learn how to write your own device.
 * <p>
 * A device is a plain Java class with {@link HaDevice}. Every field below is one entity, a single
 * value that Home Assistant displays, keeps in its history and can use in automations. The field
 * {@link #batteryLevel} is a good example. Its declaration answers three questions:
 * <ul>
 * <li>What is it? {@link Sensor} gives the name, the unit and the device class. Home Assistant
 * uses them to display the value in the right way.</li>
 * <li>Where does the value come from? {@code Source.of(Battery::level)} points to a method of
 * {@link Battery}. It is an ordinary CDI bean that reads a file and knows nothing about Home
 * Assistant.</li>
 * <li>How often is it read? {@link Sampling} says every 10 seconds.</li>
 * </ul>
 * The class only describes the laptop, and the framework does the rest. At start it announces the
 * laptop and its entities to Home Assistant over MQTT, so there is nothing to configure there. Then
 * it reads every value in its own period and sends it when it changes.
 * <p>
 * To add an entity, write a method that reads the value, for example in {@link Computer}, and add a
 * field that points to it.
 * <p>
 * Icons mostly come for free. The battery entities get them from the device class, and Home
 * Assistant changes them with the value. No device class fits the load and the free memory in
 * percent, so these two declare an {@code icon}. Without it, they would get the same icon of an eye
 * as any other sensor.
 *
 * @see Battery
 * @see Computer
 */
@HaDevice(
	id = "dell_laptop",
	name = "Dell Laptop",
	manufacturer = "Dell",
	model = "Latitude 5420")
public class Laptop {

	/**
	 * Charge left in the battery. The device class is what gives the device its battery icon in
	 * the list of devices.
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Battery level",
		unit = "%",
		deviceClass = SensorDeviceClass.BATTERY,
		stateClass = MEASUREMENT)
	State<Integer> batteryLevel = Source.of(Battery::level);

	/**
	 * ON when the laptop is plugged in, also when the battery is already full. Home Assistant then
	 * changes the battery icon to a charging one.
	 */
	@Sampling(every = "10s")
	@BinarySensor(
		name = "Battery charging",
		deviceClass = BATTERY_CHARGING)
	State<Boolean> batteryCharging = Source.of(Battery::isPluggedIn);

	/**
	 * ON when the battery is low, for example to send a notification from an automation.
	 */
	@Sampling(every = "10s")
	@BinarySensor(
		name = "Battery low",
		deviceClass = BinarySensorDeviceClass.BATTERY)
	State<Boolean> batteryLow = Source.of(Battery::isLow);

	/**
	 * Seconds since the laptop started. It is read once a minute, because nobody needs a new value
	 * in Home Assistant every second.
	 */
	@Sampling(every = "1m")
	@Sensor(
		name = "Uptime",
		unit = "s",
		deviceClass = DURATION,
		stateClass = TOTAL_INCREASING)
	State<Long> uptime = Source.of(Computer::uptime);

	/**
	 * Load of all processors.
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "Load",
		unit = "%",
		stateClass = MEASUREMENT,
		icon = "mdi:cpu-64-bit")
	State<Long> load = Source.of(Computer::load);

	/**
	 * Memory that programs can still use.
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Free memory",
		unit = "%",
		stateClass = MEASUREMENT,
		icon = "mdi:memory")
	State<Long> freeMemory = Source.of(Computer::freeMemory);
}
