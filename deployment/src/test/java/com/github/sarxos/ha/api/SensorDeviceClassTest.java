package com.github.sarxos.ha.api;

import static com.github.sarxos.ha.api.SensorDeviceClass.AQI;
import static com.github.sarxos.ha.api.SensorDeviceClass.DATE;
import static com.github.sarxos.ha.api.SensorDeviceClass.DURATION;
import static com.github.sarxos.ha.api.SensorDeviceClass.MONETARY;
import static com.github.sarxos.ha.api.SensorDeviceClass.NONE;
import static com.github.sarxos.ha.api.SensorDeviceClass.POWER;
import static com.github.sarxos.ha.api.SensorDeviceClass.POWER_FACTOR;
import static com.github.sarxos.ha.api.SensorDeviceClass.PRESSURE;
import static com.github.sarxos.ha.api.Units.NO_UNIT;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;


/**
 * The device classes accept the same units as Home Assistant.
 */
class SensorDeviceClassTest {

	/**
	 * Unit with the micro sign, as most keyboards type it.
	 */
	private static final String MICROSECOND_WITH_MICRO_SIGN = "\u00B5s";

	/**
	 * Unit with the Greek letter mu, as Home Assistant has it.
	 */
	private static final String MICROSECOND_WITH_GREEK_MU = "\u03BCs";

	@ParameterizedTest
	@ValueSource(strings = { MICROSECOND_WITH_MICRO_SIGN, MICROSECOND_WITH_GREEK_MU })
	void test_acceptsBothMicroCharacters(final String unit) {
		assertThat(DURATION.accepts(unit)).isTrue();
	}

	@Test
	void test_acceptsAnyUnitWithoutDeviceClass() {
		assertThat(NONE.accepts("furlong")).isTrue();
	}

	/**
	 * Home Assistant knows the unit, but not for this device class.
	 */
	@Test
	void test_refusesBtuForPower() {
		assertThat(POWER.accepts("BTU/h")).isFalse();
	}

	@Test
	void test_refusesPressureUnitUnknownToHomeAssistant() {
		assertThat(PRESSURE.accepts("mmH₂O")).isFalse();
	}

	@Test
	void test_acceptsOnlyValueWithoutUnitForAirQualityIndex() {
		assertThat(AQI.accepts(NO_UNIT)).isTrue();
		assertThat(AQI.accepts("%")).isFalse();
	}

	@Test
	void test_acceptsPowerFactorWithAndWithoutUnit() {
		assertThat(POWER_FACTOR.accepts(NO_UNIT)).isTrue();
		assertThat(POWER_FACTOR.accepts("%")).isTrue();
	}

	@Test
	void test_acceptsAnyCurrency() {
		assertThat(MONETARY.accepts("PLN")).isTrue();
	}

	@Test
	void test_dividesClassesIntoTextsAndNumbers() {

		assertThat(DATE.isText()).isTrue();
		assertThat(DATE.isNumeric()).isFalse();

		assertThat(POWER.isText()).isFalse();
		assertThat(POWER.isNumeric()).isTrue();

		assertThat(NONE.isText()).isFalse();
		assertThat(NONE.isNumeric()).isFalse();
	}
}
