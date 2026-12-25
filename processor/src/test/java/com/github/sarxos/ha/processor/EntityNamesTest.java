package com.github.sarxos.ha.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.Names;

import jakarta.enterprise.inject.Produces;


/**
 * Checks that the processor names entities and annotations the same way as the extension. The
 * processor has copies, because it does not depend on the runtime module.
 */
class EntityNamesTest {

	/**
	 * Names of fields and methods - simple, with digits and with abbreviations.
	 *
	 * @return The member names
	 */
	static Stream<String> members() {
		return Stream.of(
			"level",
			"liquidLevel",
			"upperLevel2",
			"pumpOnTime",
			"level2Max",
			"HTTPServer",
			"cpuHTTPLoad",
			"aBCd",
			"ABc");
	}

	@ParameterizedTest
	@MethodSource("members")
	void test_idIsSameAsInRuntime(final String member) {
		assertThat(EntityNames.id(member)).isEqualTo(Names.snake(member));
	}

	@Test
	void test_constantIsIdInUpperCase() {
		assertThat(EntityNames.constant("liquid_level")).isEqualTo("LIQUID_LEVEL");
	}

	@Test
	void test_annotationNamesMatchApi() {

		assertThat(ApiNames.HA_DEVICE).isEqualTo(HaDevice.class.getName());
		assertThat(ApiNames.PRODUCES).isEqualTo(Produces.class.getName());
		assertThat(ApiNames.REDUCER).isEqualTo(Reducer.class.getName());
		assertThat(ApiNames.ENTITY_ANNOTATIONS).containsExactly(
			Sensor.class.getName(),
			BinarySensor.class.getName(),
			Switch.class.getName(),
			Numeric.class.getName());
	}
}
