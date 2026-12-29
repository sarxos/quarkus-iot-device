package com.github.sarxos.ha.api;

import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT_ANGLE;
import static com.github.sarxos.ha.api.Units.DEGREE;
import static com.github.sarxos.ha.api.Units.NO_UNIT;
import static com.github.sarxos.ha.api.Units.isAngle;
import static com.github.sarxos.ha.api.Units.isDegreeUnit;
import static com.github.sarxos.ha.api.Units.normalize;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;


/**
 * Units have one form of the prefix micro, and only the degree is a unit of an angle.
 */
class UnitsTest {

	@Test
	void test_replacesMicroSignWithGreekMu() {
		assertThat(normalize("\u00B5A")).isEqualTo("\u03BCA");
		assertThat(normalize("\u03BCA")).isEqualTo("\u03BCA");
	}

	@Test
	void test_keepsOtherUnits() {
		assertThat(normalize("°C")).isEqualTo("°C");
		assertThat(normalize(NO_UNIT)).isEqualTo(NO_UNIT);
	}

	@Test
	void test_recognizesOnlyDegreeOfAngle() {
		assertThat(isDegreeUnit(DEGREE)).isTrue();
		assertThat(isDegreeUnit("°C")).isFalse();
		assertThat(isDegreeUnit(NO_UNIT)).isFalse();
	}

	@Test
	void test_recognizesStateClassOfAngle() {
		assertThat(isAngle(MEASUREMENT_ANGLE)).isTrue();
		assertThat(isAngle(MEASUREMENT)).isFalse();
	}
}
