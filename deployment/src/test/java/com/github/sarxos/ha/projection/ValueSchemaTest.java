package com.github.sarxos.ha.projection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.sarxos.ha.runtime.EntityKind;


/**
 * The schema of an entity describes the text form of its values.
 */
class ValueSchemaTest {

	@Test
	void test_describesBooleanAsTwoTexts() {

		final var pump = EntityView
			.builder()
			.name("Pump")
			.valueType("Boolean")
			.build();

		assertThat(ValueSchema.ofState(pump)).isEqualTo(Map.of(
			"title", "Pump",
			"type", "string",
			"enum", List.of("ON", "OFF")));
	}

	@Test
	void test_describesCommandWithRangeAndHasStepOnlyInDescription() {

		final var level = EntityView
			.builder()
			.name("Upper level")
			.valueType("Double")
			.unit("cm")
			.min(0.0)
			.max(200.0)
			.step(0.5)
			.build();

		assertThat(ValueSchema.ofCommand(level)).isEqualTo(Map.of(
			"title", "Upper level",
			"description", "Unit: cm. Minimum: 0. Maximum: 200. Step: 0.5.",
			"type", "number",
			"minimum", 0.0,
			"maximum", 200.0));
	}

	@Test
	void test_describesStateWithoutRange() {

		final var level = EntityView
			.builder()
			.name("Upper level")
			.valueType("Double")
			.unit("cm")
			.min(0.0)
			.max(200.0)
			.step(0.5)
			.build();

		assertThat(ValueSchema.ofState(level)).isEqualTo(Map.of(
			"title", "Upper level",
			"description", "Unit: cm.",
			"type", "number"));
	}

	@Test
	void test_describesWholeNumberWithDeviceClass() {

		final var uptime = EntityView
			.builder()
			.name("Uptime")
			.valueType("Long")
			.unit("s")
			.deviceClass("duration")
			.build();

		assertThat(ValueSchema.ofState(uptime)).isEqualTo(Map.of(
			"title", "Uptime",
			"description", "Unit: s. Device class: duration.",
			"type", "integer",
			"format", "int64"));
	}

	@Test
	void test_describesStateOfReducerAsObject() {

		final var pumpState = EntityView
			.builder()
			.name("Pump state")
			.valueType("Pump")
			.states(List.of("Off", "Tripped"))
			.build();

		assertThat(ValueSchema.ofState(pumpState)).isEqualTo(Map.of(
			"title", "Pump state",
			"type", "object",
			"properties", Map.of(
				"state", Map.of(
					"type", "string",
					"enum", List.of("Off", "Tripped")),
				"attributes", Map.of("type", "object")),
			"required", List.of("state", "attributes")));
	}

	@ParameterizedTest
	@MethodSource("valueTypes")
	void test_knowsEveryValueTypeOfEntities(final Class<?> valueType) {

		final var entity = EntityView
			.builder()
			.name("Entity")
			.valueType(valueType.getSimpleName())
			.build();

		assertThat(ValueSchema.ofState(entity)).containsKey("type");
	}

	@Test
	void test_refusesUnknownValueType() {

		final var entity = EntityView
			.builder()
			.name("Entity")
			.valueType("Duration")
			.build();

		assertThatThrownBy(() -> ValueSchema.ofState(entity))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Duration");
	}

	/**
	 * Lists the value types that entities of any kind can have.
	 *
	 * @return Value types without repetitions
	 */
	static Stream<Class<?>> valueTypes() {
		return Arrays
			.stream(EntityKind.values())
			.map(EntityKind::valueTypes)
			.<Class<?>> flatMap(List::stream)
			.distinct();
	}
}
