package com.github.sarxos.ha.api;

/**
 * Home Assistant device classes of numbers. The device class decides the icon and the units Home
 * Assistant accepts for the number, and Home Assistant can convert the number to the unit that the
 * user prefers.
 * <p>
 * These are the {@link SensorDeviceClass} classes whose value is a number, with the same units. A
 * date or another text is not here, so such a mistake does not even compile.
 * <p>
 * Refresh this enum together with {@link SensorDeviceClass}. The list in Home Assistant is
 * {@code NumberDeviceClass} in {@code homeassistant/components/number/const.py} in the
 * <a href="https://github.com/home-assistant/core">home-assistant/core</a> repository, here from
 * version 2026.12.3.
 */
public enum NumericDeviceClass implements DeviceClass {

	/**
	 * No device class, the attribute is omitted. Any unit, or none, is accepted.
	 */
	NONE(SensorDeviceClass.NONE),

	/**
	 * Mass of water in a volume of air, for example in grams per cubic meter.
	 */
	ABSOLUTE_HUMIDITY(SensorDeviceClass.ABSOLUTE_HUMIDITY),

	/**
	 * Apparent power of an alternating current, for example in VA.
	 */
	APPARENT_POWER(SensorDeviceClass.APPARENT_POWER),

	/**
	 * Air quality index.
	 */
	AQI(SensorDeviceClass.AQI),

	/**
	 * Area, for example in square meters.
	 */
	AREA(SensorDeviceClass.AREA),

	/**
	 * Pressure of the air outside, for example in hPa.
	 */
	ATMOSPHERIC_PRESSURE(SensorDeviceClass.ATMOSPHERIC_PRESSURE),

	/**
	 * Charge left in a battery, in %.
	 */
	BATTERY(SensorDeviceClass.BATTERY),

	/**
	 * Concentration of glucose in blood, for example in mg/dL.
	 */
	BLOOD_GLUCOSE_CONCENTRATION(SensorDeviceClass.BLOOD_GLUCOSE_CONCENTRATION),

	/**
	 * Concentration of carbon dioxide, in ppm.
	 */
	CARBON_DIOXIDE(SensorDeviceClass.CARBON_DIOXIDE),

	/**
	 * Concentration of carbon monoxide, for example in ppm.
	 */
	CARBON_MONOXIDE(SensorDeviceClass.CARBON_MONOXIDE),

	/**
	 * Conductivity, for example of water, in microsiemens per centimeter.
	 */
	CONDUCTIVITY(SensorDeviceClass.CONDUCTIVITY),

	/**
	 * Electric current, for example in A.
	 */
	CURRENT(SensorDeviceClass.CURRENT),

	/**
	 * Data rate, for example in Mbit/s.
	 */
	DATA_RATE(SensorDeviceClass.DATA_RATE),

	/**
	 * Data size, for example in kB.
	 */
	DATA_SIZE(SensorDeviceClass.DATA_SIZE),

	/**
	 * Distance, for example in cm.
	 */
	DISTANCE(SensorDeviceClass.DISTANCE),

	/**
	 * Duration, for example in s.
	 */
	DURATION(SensorDeviceClass.DURATION),

	/**
	 * Energy that was produced or used, for example in kWh.
	 */
	ENERGY(SensorDeviceClass.ENERGY),

	/**
	 * Energy used on a distance, for example by an electric car, in kWh/100km.
	 */
	ENERGY_DISTANCE(SensorDeviceClass.ENERGY_DISTANCE),

	/**
	 * Energy that is now stored, for example in a battery, in kWh.
	 */
	ENERGY_STORAGE(SensorDeviceClass.ENERGY_STORAGE),

	/**
	 * Frequency, for example in Hz.
	 */
	FREQUENCY(SensorDeviceClass.FREQUENCY),

	/**
	 * Volume of used gas, for example in cubic meters.
	 */
	GAS(SensorDeviceClass.GAS),

	/**
	 * Relative humidity in %.
	 */
	HUMIDITY(SensorDeviceClass.HUMIDITY),

	/**
	 * Illuminance in lx.
	 */
	ILLUMINANCE(SensorDeviceClass.ILLUMINANCE),

	/**
	 * Irradiance, for example of the sun, in watts per square meter.
	 */
	IRRADIANCE(SensorDeviceClass.IRRADIANCE),

	/**
	 * Moisture in %, for example of soil.
	 */
	MOISTURE(SensorDeviceClass.MOISTURE),

	/**
	 * Amount of money.
	 */
	MONETARY(SensorDeviceClass.MONETARY),

	/**
	 * Concentration of nitrogen dioxide, for example in micrograms per cubic meter.
	 */
	NITROGEN_DIOXIDE(SensorDeviceClass.NITROGEN_DIOXIDE),

	/**
	 * Concentration of nitrogen monoxide, for example in micrograms per cubic meter.
	 */
	NITROGEN_MONOXIDE(SensorDeviceClass.NITROGEN_MONOXIDE),

	/**
	 * Concentration of nitrous oxide, in micrograms per cubic meter.
	 */
	NITROUS_OXIDE(SensorDeviceClass.NITROUS_OXIDE),

	/**
	 * Concentration of ozone, for example in micrograms per cubic meter.
	 */
	OZONE(SensorDeviceClass.OZONE),

	/**
	 * Acidity of water, from 0 to 14.
	 */
	PH(SensorDeviceClass.PH),

	/**
	 * Concentration of particles smaller than 1 micrometer, in micrograms per cubic meter.
	 */
	PM1(SensorDeviceClass.PM1),

	/**
	 * Concentration of particles smaller than 10 micrometers, in micrograms per cubic meter.
	 */
	PM10(SensorDeviceClass.PM10),

	/**
	 * Concentration of particles smaller than 2.5 micrometers, in micrograms per cubic meter.
	 */
	PM25(SensorDeviceClass.PM25),

	/**
	 * Concentration of particles smaller than 4 micrometers, in micrograms per cubic meter.
	 */
	PM4(SensorDeviceClass.PM4),

	/**
	 * Power, for example in W.
	 */
	POWER(SensorDeviceClass.POWER),

	/**
	 * Power factor of an alternating current, in % or without a unit.
	 */
	POWER_FACTOR(SensorDeviceClass.POWER_FACTOR),

	/**
	 * Amount of rain or snow, for example in mm.
	 */
	PRECIPITATION(SensorDeviceClass.PRECIPITATION),

	/**
	 * Intensity of rain or snow, for example in mm/h.
	 */
	PRECIPITATION_INTENSITY(SensorDeviceClass.PRECIPITATION_INTENSITY),

	/**
	 * Pressure, for example in hPa.
	 */
	PRESSURE(SensorDeviceClass.PRESSURE),

	/**
	 * Concentration of radon, for example in becquerels per cubic meter.
	 */
	RADON(SensorDeviceClass.RADON),

	/**
	 * Reactive energy of an alternating current, for example in kvarh.
	 */
	REACTIVE_ENERGY(SensorDeviceClass.REACTIVE_ENERGY),

	/**
	 * Reactive power of an alternating current, for example in var.
	 */
	REACTIVE_POWER(SensorDeviceClass.REACTIVE_POWER),

	/**
	 * Signal strength, for example in dBm.
	 */
	SIGNAL_STRENGTH(SensorDeviceClass.SIGNAL_STRENGTH),

	/**
	 * Sound pressure, for example in dB.
	 */
	SOUND_PRESSURE(SensorDeviceClass.SOUND_PRESSURE),

	/**
	 * Speed, for example in m/s.
	 */
	SPEED(SensorDeviceClass.SPEED),

	/**
	 * Concentration of sulphur dioxide, for example in micrograms per cubic meter.
	 */
	SULPHUR_DIOXIDE(SensorDeviceClass.SULPHUR_DIOXIDE),

	/**
	 * Temperature, for example in degrees Celsius.
	 */
	TEMPERATURE(SensorDeviceClass.TEMPERATURE),

	/**
	 * Difference of two temperatures, for example a hysteresis in degrees Celsius.
	 */
	TEMPERATURE_DELTA(SensorDeviceClass.TEMPERATURE_DELTA),

	/**
	 * Concentration of volatile organic compounds as mass in a volume, for example in micrograms per
	 * cubic meter.
	 */
	VOLATILE_ORGANIC_COMPOUNDS(SensorDeviceClass.VOLATILE_ORGANIC_COMPOUNDS),

	/**
	 * Concentration of volatile organic compounds as a ratio, for example in ppb.
	 */
	VOLATILE_ORGANIC_COMPOUNDS_PARTS(SensorDeviceClass.VOLATILE_ORGANIC_COMPOUNDS_PARTS),

	/**
	 * Voltage, for example in V.
	 */
	VOLTAGE(SensorDeviceClass.VOLTAGE),

	/**
	 * Volume of a flow or a change, for example in L.
	 */
	VOLUME(SensorDeviceClass.VOLUME),

	/**
	 * Flow rate, for example in L/min.
	 */
	VOLUME_FLOW_RATE(SensorDeviceClass.VOLUME_FLOW_RATE),

	/**
	 * Volume stored in a container, for example in L.
	 */
	VOLUME_STORAGE(SensorDeviceClass.VOLUME_STORAGE),

	/**
	 * Water consumption, for example in L.
	 */
	WATER(SensorDeviceClass.WATER),

	/**
	 * Weight, for example in kg.
	 */
	WEIGHT(SensorDeviceClass.WEIGHT),

	/**
	 * Direction of the wind in degrees.
	 */
	WIND_DIRECTION(SensorDeviceClass.WIND_DIRECTION),

	/**
	 * Speed of the wind, for example in m/s.
	 */
	WIND_SPEED(SensorDeviceClass.WIND_SPEED);

	private final SensorDeviceClass sensorClass;

	NumericDeviceClass(final SensorDeviceClass sensorClass) {
		this.sensorClass = sensorClass;
	}

	/**
	 * Returns the device class of a sensor that measures the same thing. It has the list of units.
	 *
	 * @return Device class of a sensor
	 */
	public SensorDeviceClass sensorClass() {
		return sensorClass;
	}
}
