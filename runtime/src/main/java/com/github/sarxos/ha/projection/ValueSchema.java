package com.github.sarxos.ha.projection;

import static com.github.sarxos.ha.runtime.ReducerStateCodec.ATTRIBUTES;
import static com.github.sarxos.ha.runtime.ReducerStateCodec.STATE;
import static java.util.stream.Collectors.joining;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.github.sarxos.ha.runtime.ReducerStateCodec;
import com.github.sarxos.ha.runtime.Values;


/**
 * Describes the values of an entity as JSON Schema, so other software knows what to expect and what
 * to send. The schema describes the text form of a value, the one that {@link Values} writes and
 * reads:
 * <ul>
 * <li>A boolean is one of two texts, {@code ON} or {@code OFF}.</li>
 * <li>A number is written with a dot and without grouping, for example {@code 42.5}. This is also a
 * number in JSON, so the schema has a number type and can have a range.</li>
 * <li>A text is any text.</li>
 * <li>A state of a reducer is a JSON object with the name of the state and its attributes, see
 * {@link ReducerStateCodec}.</li>
 * </ul>
 * A command of a number has its range and a state has none ({@link #ofCommand}, {@link #ofState}). The schema only
 * describes. The registry validates every command itself.
 */
public final class ValueSchema {

	/**
	 * Schema type of a text.
	 */
	public static final String STRING = "string";

	/**
	 * Schema type of a JSON object.
	 */
	private static final String OBJECT = "object";

	/**
	 * Hidden, because the class has static methods only.
	 */
	private ValueSchema() {
		// Knows what every value looks like, but has none.
	}

	/**
	 * Makes the schema of the values that an entity can have. It has no range, because the range
	 * limits only commands. The code of a device can set a value outside it.
	 *
	 * @param entity the view of the entity
	 * @return JSON Schema, in a stable key order
	 * @throws IllegalArgumentException when the value type has no schema
	 */
	public static Map<String, Object> ofState(final EntityView entity) {

		final var unit = detail("Unit", entity.unit());
		final var deviceClass = detail("Device class", entity.deviceClass());

		return schema(entity, unit, deviceClass);
	}

	/**
	 * Makes the schema of the values that a command can set, with the range of the entity. The
	 * range is also in the description, because viewers of a schema can hide its details. The step
	 * is only in the description. It is a hint for the editor in a user interface, and the registry
	 * accepts also a number between two steps, so a {@code multipleOf} in the schema would refuse
	 * good values.
	 *
	 * @param entity the view of the entity
	 * @return JSON Schema, in a stable key order
	 * @throws IllegalArgumentException when the value type has no schema
	 */
	public static Map<String, Object> ofCommand(final EntityView entity) {

		final var unit = detail("Unit", entity.unit());
		final var deviceClass = detail("Device class", entity.deviceClass());
		final var min = detail("Minimum", Values.format(entity.min()));
		final var max = detail("Maximum", Values.format(entity.max()));
		final var step = detail("Step", Values.format(entity.step()));
		final var schema = schema(entity, unit, deviceClass, min, max, step);

		putIfPresent(schema, "minimum", entity.min());
		putIfPresent(schema, "maximum", entity.max());

		return schema;
	}

	/**
	 * Makes the part that both schemas have - the name, the description and the value type.
	 *
	 * @param entity the view of the entity
	 * @param details the sentences of the description, an empty one is left out
	 * @return JSON Schema, in a stable key order
	 */
	private static Map<String, Object> schema(final EntityView entity, final String... details) {

		final var schema = new LinkedHashMap<String, Object>();
		final var name = entity.name();
		final var type = type(entity);
		final var description = Stream
			.of(details)
			.filter(detail -> !detail.isEmpty())
			.collect(joining(" "));

		schema.put("title", name);

		if (!description.isEmpty()) {
			schema.put("description", description);
		}

		schema.putAll(type);

		return schema;
	}

	/**
	 * Describes the value type. An unknown type is an error, because a schema that leaves the type
	 * out would accept everything. A test makes the schema of every type that entities can have.
	 *
	 * @param entity the view of the entity
	 * @return Part of the schema with the type
	 */
	private static Map<String, Object> type(final EntityView entity) {

		final var states = entity.states();
		final var isReducer = states != null;

		if (isReducer) {
			return stateType(states);
		}

		final var valueType = entity.valueType();

		return switch (valueType) {
			case "Boolean" -> booleanType();
			case "Double" -> Map.of("type", "number");
			case "Integer" -> integerType("int32");
			case "Long" -> integerType("int64");
			case "String" -> Map.of("type", STRING);
			default -> throw new IllegalArgumentException("Value type %s has no schema".formatted(valueType));
		};
	}

	/**
	 * Describes a boolean, in the form the application publishes it.
	 *
	 * @return Part of the schema with the type
	 */
	private static Map<String, Object> booleanType() {

		final var on = Values.format(Boolean.TRUE);
		final var off = Values.format(Boolean.FALSE);
		final var type = new LinkedHashMap<String, Object>();

		type.put("type", STRING);
		type.put("enum", List.of(on, off));

		return type;
	}

	/**
	 * Describes the state of a reducer. The attributes depend on the state, so the schema does not
	 * list them.
	 *
	 * @param states names of the states
	 * @return Part of the schema with the type
	 */
	private static Map<String, Object> stateType(final List<String> states) {

		final var name = new LinkedHashMap<String, Object>();

		name.put("type", STRING);
		name.put("enum", states);

		final var properties = new LinkedHashMap<String, Object>();

		properties.put(STATE, name);
		properties.put(ATTRIBUTES, Map.of("type", OBJECT));

		final var type = new LinkedHashMap<String, Object>();

		type.put("type", OBJECT);
		type.put("properties", properties);
		type.put("required", List.copyOf(properties.keySet()));

		return type;
	}

	/**
	 * Describes a whole number.
	 *
	 * @param format the size of the number, {@code int32} or {@code int64}
	 * @return Part of the schema with the type
	 */
	private static Map<String, Object> integerType(final String format) {

		final var type = new LinkedHashMap<String, Object>();

		type.put("type", "integer");
		type.put("format", format);

		return type;
	}

	/**
	 * Writes one detail of the entity as a sentence. A detail is a single fact that helps a reader
	 * to understand the value - its unit, device class, minimum, maximum or step. The sentences
	 * together make the {@code description} of the schema, for example
	 * {@code Unit: cm. Minimum: 0. Maximum: 200. Step: 1.}
	 *
	 * @param label the label, for example {@code Unit}
	 * @param value the value, may be {@code null}
	 * @return Sentence, for example {@code Unit: cm.}, empty for {@code null}
	 */
	private static String detail(final String label, final String value) {

		if (value == null) {
			return "";
		}

		return "%s: %s.".formatted(label, value);
	}

	/**
	 * Puts a limit into the schema when the entity has it.
	 *
	 * @param schema the schema written so far
	 * @param key the key of the limit
	 * @param limit the limit, may be {@code null}
	 */
	private static void putIfPresent(final Map<String, Object> schema, final String key, final Double limit) {
		if (limit != null) {
			schema.put(key, limit);
		}
	}
}
