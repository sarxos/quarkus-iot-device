package com.github.sarxos.ha.api;

import static com.github.sarxos.ha.api.Units.NO_UNIT;
import static com.github.sarxos.ha.api.Units.normalize;

import java.util.List;


/**
 * Home Assistant device classes of sensors. The device class decides the icon and the units Home
 * Assistant accepts for the sensor. A sensor whose unit is not accepted by its device class
 * is refused by Home Assistant, so the build checks the pair with {@link #accepts(String)}.
 * <p>
 * The classes and the units are a copy of the lists in Home Assistant 2026.12.3. Home Assistant
 * adds new ones from time to time, so this copy needs a refresh now and then. The lists are in the
 * <a href="https://github.com/home-assistant/core">home-assistant/core</a> repository:
 * <ul>
 * <li>{@code DEVICE_CLASS_UNITS} in {@code homeassistant/components/sensor/const.py} - the device
 * classes with their units</li>
 * <li>{@code UnitOf...} in {@code homeassistant/const.py} - the text of each unit</li>
 * </ul>
 * A class that has banana units always lists the SI units first, under the comment "SI units.", and
 * then the rest under the comment "Banana units.". Keep it so after a refresh. The first group also
 * has units from outside SI that are in common use with it, for example bar or L.
 */
public enum SensorDeviceClass implements DeviceClass {

	/**
	 * No device class, the attribute is omitted. Any unit, or none, is accepted.
	 */
	NONE,

	/**
	 * Mass of water in a volume of air, for example in grams per cubic meter. For the humidity in %,
	 * use {@link #HUMIDITY}.
	 */
	ABSOLUTE_HUMIDITY(
		"g/m³",
		"mg/m³"),

	/**
	 * Apparent power of an alternating current, for example in VA.
	 */
	APPARENT_POWER(
		"mVA",
		"VA",
		"kVA"),

	/**
	 * Air quality index. It is a bare number, so it has no unit.
	 */
	AQI(NO_UNIT),

	/**
	 * Area, for example in square meters.
	 */
	AREA(
		// SI units.
		"m²",
		"cm²",
		"km²",
		"mm²",
		"ha",
		// Banana units.
		"in²",
		"ft²",
		"yd²",
		"mi²",
		"ac"),

	/**
	 * Pressure of the air outside, for example in hPa. For any other pressure, use {@link #PRESSURE}.
	 */
	ATMOSPHERIC_PRESSURE(
		// SI units.
		"mPa",
		"Pa",
		"hPa",
		"kPa",
		"bar",
		"cbar",
		"mbar",
		"mmHg",
		"atm",
		// Banana units.
		"inHg",
		"inH₂O",
		"psi"),

	/**
	 * Charge left in a battery, in %. Home Assistant displays the level and a battery icon in the
	 * list of devices, next to the device that has a sensor of this class.
	 */
	BATTERY("%"),

	/**
	 * Concentration of glucose in blood, for example in mg/dL.
	 */
	BLOOD_GLUCOSE_CONCENTRATION(
		"mg/dL",
		"mmol/L"),

	/**
	 * Concentration of carbon dioxide, in ppm.
	 */
	CARBON_DIOXIDE("ppm"),

	/**
	 * Concentration of carbon monoxide, for example in ppm.
	 */
	CARBON_MONOXIDE(
		"ppb",
		"ppm",
		"mg/m³",
		"μg/m³"),

	/**
	 * Conductivity, for example of water, in microsiemens per centimeter.
	 */
	CONDUCTIVITY(
		"S/cm",
		"μS/cm",
		"mS/cm"),

	/**
	 * Electric current, for example in A.
	 */
	CURRENT(
		"A",
		"mA",
		"μA"),

	/**
	 * Data rate, for example in Mbit/s.
	 */
	DATA_RATE(
		"bit/s",
		"kbit/s",
		"Mbit/s",
		"Gbit/s",
		"B/s",
		"kB/s",
		"MB/s",
		"GB/s",
		"KiB/s",
		"MiB/s",
		"GiB/s"),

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
	 * Date without time, as text in the ISO 8601 form, for example {@code 2026-12-29}. It has no unit
	 * and no state class.
	 */
	DATE(NO_UNIT),

	/**
	 * Distance, for example in cm.
	 */
	DISTANCE(
		// SI units.
		"km",
		"m",
		"cm",
		"mm",
		"nmi",
		// Banana units.
		"mi",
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
	 * Energy that was produced or used, for example in kWh. For the energy left in a battery, use
	 * {@link #ENERGY_STORAGE}.
	 */
	ENERGY(
		// SI units.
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
		"Gcal",
		// Banana units.
		"thm"),

	/**
	 * Energy used on a distance, for example by an electric car, in kWh/100km.
	 */
	ENERGY_DISTANCE(
		// SI units.
		"kWh/100km",
		"Wh/km",
		"km/kWh",
		// Banana units.
		"mi/kWh"),

	/**
	 * Energy that is now stored, for example in a battery, in kWh.
	 */
	ENERGY_STORAGE(
		// SI units.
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
		"Gcal",
		// Banana units.
		"thm"),

	/**
	 * Text that is one of a fixed list of values, for example a mode of a device. It has no unit and
	 * no state class.
	 */
	ENUM(NO_UNIT),

	/**
	 * Frequency, for example in Hz.
	 */
	FREQUENCY(
		"mHz",
		"Hz",
		"kHz",
		"MHz",
		"GHz"),

	/**
	 * Volume of used gas, for example in cubic meters.
	 */
	GAS(
		// SI units.
		"m³",
		"L",
		// Banana units.
		"CCF",
		"ft³",
		"MCF"),

	/**
	 * Relative humidity in %.
	 */
	HUMIDITY("%"),

	/**
	 * Illuminance in lx.
	 */
	ILLUMINANCE("lx"),

	/**
	 * Irradiance, for example of the sun, in watts per square meter.
	 */
	IRRADIANCE(
		// SI units.
		"W/m²",
		// Banana units.
		"BTU/(h⋅ft²)"),

	/**
	 * Moisture in %, for example of soil.
	 */
	MOISTURE("%"),

	/**
	 * Amount of money. The unit is the ISO 4217 code of the currency, for example PLN. Home Assistant
	 * does not check it, so any unit is accepted.
	 */
	MONETARY,

	/**
	 * Concentration of nitrogen dioxide, for example in micrograms per cubic meter.
	 */
	NITROGEN_DIOXIDE(
		"ppb",
		"ppm",
		"μg/m³"),

	/**
	 * Concentration of nitrogen monoxide, for example in micrograms per cubic meter.
	 */
	NITROGEN_MONOXIDE(
		"ppb",
		"μg/m³"),

	/**
	 * Concentration of nitrous oxide, in micrograms per cubic meter.
	 */
	NITROUS_OXIDE("μg/m³"),

	/**
	 * Concentration of ozone, for example in micrograms per cubic meter.
	 */
	OZONE(
		"ppb",
		"ppm",
		"μg/m³"),

	/**
	 * Acidity of water, from 0 to 14. It is a bare number, so it has no unit.
	 */
	PH(NO_UNIT),

	/**
	 * Concentration of particles smaller than 1 micrometer, in micrograms per cubic meter.
	 */
	PM1("μg/m³"),

	/**
	 * Concentration of particles smaller than 10 micrometers, in micrograms per cubic meter.
	 */
	PM10("μg/m³"),

	/**
	 * Concentration of particles smaller than 2.5 micrometers, in micrograms per cubic meter. The
	 * name has no dot, so it does not mean 25 micrometers.
	 */
	PM25("μg/m³"),

	/**
	 * Concentration of particles smaller than 4 micrometers, in micrograms per cubic meter.
	 */
	PM4("μg/m³"),

	/**
	 * Power, for example in W.
	 */
	POWER(
		"mW",
		"W",
		"kW",
		"MW",
		"GW",
		"TW"),

	/**
	 * Power factor of an alternating current, in % or without a unit.
	 */
	POWER_FACTOR(
		"%",
		NO_UNIT),

	/**
	 * Amount of rain or snow, for example in mm.
	 */
	PRECIPITATION(
		// SI units.
		"mm",
		"cm",
		// Banana units.
		"in"),

	/**
	 * Intensity of rain or snow, for example in mm/h.
	 */
	PRECIPITATION_INTENSITY(
		// SI units.
		"mm/d",
		"mm/h",
		// Banana units.
		"in/d",
		"in/h"),

	/**
	 * Pressure, for example in hPa.
	 */
	PRESSURE(
		// SI units.
		"Pa",
		"kPa",
		"hPa",
		"bar",
		"cbar",
		"mbar",
		"mmHg",
		"mPa",
		"atm",
		// Banana units.
		"inHg",
		"psi",
		"inH₂O"),

	/**
	 * Concentration of radon, for example in becquerels per cubic meter.
	 */
	RADON(
		"Bq/m³",
		"pCi/L"),

	/**
	 * Reactive energy of an alternating current, for example in kvarh.
	 */
	REACTIVE_ENERGY(
		"varh",
		"kvarh"),

	/**
	 * Reactive power of an alternating current, for example in var.
	 */
	REACTIVE_POWER(
		"mvar",
		"var",
		"kvar"),

	/**
	 * Signal strength, for example in dBm.
	 */
	SIGNAL_STRENGTH(
		"dB",
		"dBm"),

	/**
	 * Sound pressure, for example in dB.
	 */
	SOUND_PRESSURE(
		"dB",
		"dBA"),

	/**
	 * Speed, for example in m/s. For the wind, use {@link #WIND_SPEED}.
	 */
	SPEED(
		// SI units.
		"m/min",
		"m/s",
		"km/h",
		"kn",
		"mm/s",
		"mm/d",
		"mm/h",
		"Beaufort",
		// Banana units.
		"ft/s",
		"in/s",
		"mph",
		"in/d",
		"in/h"),

	/**
	 * Concentration of sulphur dioxide, for example in micrograms per cubic meter.
	 */
	SULPHUR_DIOXIDE(
		"ppb",
		"μg/m³"),

	/**
	 * Temperature, for example in degrees Celsius. For a difference of temperatures, use
	 * {@link #TEMPERATURE_DELTA}.
	 */
	TEMPERATURE(
		// SI units.
		"°C",
		"K",
		// Banana units.
		"°F"),

	/**
	 * Difference of two temperatures, for example a hysteresis in degrees Celsius. Home Assistant
	 * converts it without the offset between the scales, so 10 K is 10 degrees Celsius.
	 */
	TEMPERATURE_DELTA(
		// SI units.
		"°C",
		"K",
		// Banana units.
		"°F"),

	/**
	 * Moment in time, as text in the ISO 8601 form with a time zone, for example
	 * {@code 2026-12-29T10:15:30Z}. Home Assistant refuses a value without the time zone. It has no
	 * unit and no state class.
	 */
	TIMESTAMP(NO_UNIT),

	/**
	 * Moment of the last start of a device or a service, in the same form as {@link #TIMESTAMP}. Home
	 * Assistant ignores small changes of the value, because clocks are not exact. It has no unit and
	 * no state class.
	 */
	UPTIME(NO_UNIT),

	/**
	 * Concentration of volatile organic compounds as mass in a volume, for example in micrograms per
	 * cubic meter.
	 */
	VOLATILE_ORGANIC_COMPOUNDS(
		"μg/m³",
		"mg/m³"),

	/**
	 * Concentration of volatile organic compounds as a ratio, for example in ppb.
	 */
	VOLATILE_ORGANIC_COMPOUNDS_PARTS(
		"ppb",
		"ppm"),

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
		// SI units.
		"L",
		"mL",
		"m³",
		// Banana units.
		"gal",
		"fl. oz.",
		"ft³",
		"CCF",
		"MCF"),

	/**
	 * Flow rate, for example in L/min.
	 */
	VOLUME_FLOW_RATE(
		// SI units.
		"m³/h",
		"m³/min",
		"m³/s",
		"L/h",
		"L/min",
		"L/s",
		"mL/s",
		// Banana units.
		"ft³/min",
		"gal/h",
		"gal/min",
		"gal/d"),

	/**
	 * Volume stored in a container, for example in L.
	 */
	VOLUME_STORAGE(
		// SI units.
		"L",
		"mL",
		"m³",
		// Banana units.
		"gal",
		"fl. oz.",
		"ft³",
		"CCF",
		"MCF"),

	/**
	 * Water consumption, for example in L.
	 */
	WATER(
		// SI units.
		"L",
		"m³",
		// Banana units.
		"gal",
		"ft³",
		"CCF",
		"MCF"),

	/**
	 * Weight, for example in kg.
	 */
	WEIGHT(
		// SI units.
		"g",
		"kg",
		"mg",
		"μg",
		// Banana units.
		"oz",
		"lb",
		"st"),

	/**
	 * Direction of the wind in degrees. For statistics, use {@link StateClass#MEASUREMENT_ANGLE}.
	 */
	WIND_DIRECTION("°"),

	/**
	 * Speed of the wind, for example in m/s.
	 */
	WIND_SPEED(
		// SI units.
		"m/min",
		"m/s",
		"km/h",
		"kn",
		"mm/s",
		"Beaufort",
		// Banana units.
		"ft/s",
		"in/s",
		"mph");

	private final List<String> units;

	SensorDeviceClass(final String... units) {
		this.units = List.of(units);
	}

	/**
	 * Returns the units Home Assistant accepts for this device class. An empty text on the list
	 * means a value without a unit.
	 *
	 * @return Accepted units, an empty list for {@link #NONE} and {@link #MONETARY}, which accept any
	 */
	public List<String> units() {
		return units;
	}

	/**
	 * Checks whether Home Assistant accepts the unit for this device class. The prefix micro can be
	 * the micro sign or the Greek letter mu, because the build changes both to the one that Home
	 * Assistant has, see {@link Units#normalize(String)}.
	 *
	 * @param unit the unit, empty when the sensor has no unit
	 * @return True when Home Assistant accepts the unit
	 */
	public boolean accepts(final String unit) {

		final var isAnyUnitAccepted = units.isEmpty();

		if (isAnyUnitAccepted) {
			return true;
		}

		final var normalized = normalize(unit);

		return units.contains(normalized);
	}

	/**
	 * Indicates whether the value of a sensor with this device class is a text and not a number, for
	 * example a date. Such a sensor cannot have a unit or a state class.
	 *
	 * @return True for {@link #DATE}, {@link #ENUM}, {@link #TIMESTAMP} and {@link #UPTIME}
	 */
	public boolean isText() {
		return switch (this) {
			case DATE, ENUM, TIMESTAMP, UPTIME -> true;
			default -> false;
		};
	}

	/**
	 * Indicates whether the value of a sensor with this device class is a number.
	 *
	 * @return True for every class except {@link #NONE} and the ones with a text
	 */
	public boolean isNumeric() {

		if (this == NONE) {
			return false;
		}

		final var isText = isText();

		return !isText;
	}
}
