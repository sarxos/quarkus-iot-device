package com.github.sarxos.ha.api;

import java.util.List;


/**
 * Subset of Home Assistant sensor device classes. The device class decides the icon and the units
 * Home Assistant accepts for the sensor. A sensor whose unit is not accepted by its device class
 * is refused by Home Assistant, so the build checks the pair with {@link #accepts(String)}.
 */
public enum SensorDeviceClass {

	/**
	 * No device class, the attribute is omitted. Any unit, or none, is accepted.
	 */
	NONE,

	/**
	 * Charge left in a battery, in %. Home Assistant displays the level and a battery icon in the
	 * list of devices, next to the device that has a sensor of this class.
	 */
	BATTERY(
		"%"),

	/**
	 * Electric current, for example in A.
	 */
	CURRENT(
		"A",
		"mA"),

	/**
	 * Data size, for example in kB.
	 */
	DATA_SIZE(
		"bit",
		"kbit",
		"Mbit",
		"Gbit",
		"B",
		"kB",
		"MB",
		"GB",
		"TB",
		"PB",
		"EB",
		"ZB",
		"YB",
		"KiB",
		"MiB",
		"GiB",
		"TiB",
		"PiB",
		"EiB",
		"ZiB",
		"YiB"),

	/**
	 * Distance, for example in cm.
	 */
	DISTANCE(
		"km",
		"m",
		"cm",
		"mm",
		"mi",
		"nmi",
		"yd",
		"in",
		"ft"),

	/**
	 * Duration, for example in s.
	 */
	DURATION(
		"d",
		"h",
		"min",
		"s",
		"ms",
		"μs"),

	/**
	 * Energy, for example in kWh.
	 */
	ENERGY(
		"J",
		"kJ",
		"MJ",
		"GJ",
		"mWh",
		"Wh",
		"kWh",
		"MWh",
		"GWh",
		"TWh",
		"cal",
		"kcal",
		"Mcal",
		"Gcal"),

	/**
	 * Relative humidity in %.
	 */
	HUMIDITY(
		"%"),

	/**
	 * Power, for example in W.
	 */
	POWER(
		"mW",
		"W",
		"kW",
		"MW",
		"GW",
		"TW",
		"BTU/h"),

	/**
	 * Pressure, for example in hPa.
	 */
	PRESSURE(
		"Pa",
		"kPa",
		"hPa",
		"bar",
		"cbar",
		"mbar",
		"mmHg",
		"inHg",
		"psi",
		"mmH₂O",
		"inH₂O"),

	/**
	 * Signal strength, for example in dBm.
	 */
	SIGNAL_STRENGTH(
		"dB",
		"dBm"),

	/**
	 * Temperature, for example in degrees Celsius.
	 */
	TEMPERATURE(
		"°C",
		"°F",
		"K"),

	/**
	 * Voltage, for example in V.
	 */
	VOLTAGE(
		"V",
		"mV",
		"μV",
		"kV",
		"MV"),

	/**
	 * Volume of a flow or a change, for example in L.
	 */
	VOLUME(
		"L",
		"mL",
		"gal",
		"fl. oz.",
		"m³",
		"ft³",
		"CCF",
		"MCF"),

	/**
	 * Volume stored in a container, for example in L.
	 */
	VOLUME_STORAGE(
		"L",
		"mL",
		"gal",
		"fl. oz.",
		"m³",
		"ft³",
		"CCF",
		"MCF"),

	/**
	 * Water consumption, for example in L.
	 */
	WATER(
		"L",
		"gal",
		"m³",
		"ft³",
		"CCF",
		"MCF");

	private final List<String> units;

	SensorDeviceClass(final String... units) {
		this.units = List.of(units);
	}

	/**
	 * Returns the units Home Assistant accepts for this device class.
	 *
	 * @return Accepted units, empty for {@link #NONE}, which accepts any unit
	 */
	public List<String> units() {
		return units;
	}

	/**
	 * Checks whether Home Assistant accepts the unit for this device class.
	 *
	 * @param unit the unit, empty when the sensor has no unit
	 * @return True when Home Assistant accepts the unit
	 */
	public boolean accepts(final String unit) {

		if (this == NONE) {
			return true;
		}

		return units.contains(unit);
	}
}
