package com.github.sarxos.ha.runtime;

import static com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility.ANY;
import static com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility.NONE;
import static com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS;
import static com.fasterxml.jackson.annotation.PropertyAccessor.ALL;
import static com.fasterxml.jackson.annotation.PropertyAccessor.FIELD;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES;
import static tools.jackson.databind.SerializationFeature.FAIL_ON_EMPTY_BEANS;
import static tools.jackson.databind.cfg.DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS;
import static tools.jackson.databind.cfg.DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.github.sarxos.ha.api.Transient;

import io.quarkus.logging.Log;
import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;


/**
 * Converts the state of a reducer to its text form and back. The text is JSON with the simple
 * name of the record and its components:
 *
 * <pre>
 * {"state": "Tripped", "attributes": {"at": "2026-12-27T10:15:30Z"}}
 * </pre>
 *
 * The name and the components are in one message, so they always come from the same state. After a
 * restart the broker gives the message back, and the framework creates the state again from it.
 * <p>
 * The record can change between two versions of the application. A state must survive this,
 * because a pump that tripped before an update must not start after it. So a component that is not
 * in the message gets {@code null}, or zero when it is a primitive, and an attribute that is no
 * longer in the record is ignored.
 */
@Singleton
public class ReducerStateCodec {

	/**
	 * Field of the message with the simple name of the record.
	 */
	public static final String STATE = "state";

	/**
	 * Field of the message with the components of the record.
	 */
	public static final String ATTRIBUTES = "attributes";

	@Inject
	JsonMapper applicationMapper;

	/**
	 * Mapper of the states. It knows the Jackson modules of the application, but its settings are
	 * fixed, so a change of the application settings does not make the retained states unreadable.
	 */
	private JsonMapper mapper;

	/**
	 * Creates the mapper of the states. It takes only the components of a record. Without this, a
	 * method such as {@code isStopped()} in a state would become an attribute too.
	 */
	@PostConstruct
	void createMapper() {
		this.mapper = applicationMapper
			.rebuild()
			.changeDefaultVisibility(visibility -> visibility
				.withVisibility(ALL, NONE)
				.withVisibility(FIELD, ANY))
			.changeDefaultPropertyInclusion(_ -> JsonInclude.Value.construct(ALWAYS, ALWAYS))
			.disable(WRITE_DATES_AS_TIMESTAMPS, WRITE_DURATIONS_AS_TIMESTAMPS)
			.disable(FAIL_ON_EMPTY_BEANS)
			.disable(
				FAIL_ON_UNKNOWN_PROPERTIES,
				FAIL_ON_NULL_FOR_PRIMITIVES,
				FAIL_ON_NULL_CREATOR_PROPERTIES,
				FAIL_ON_MISSING_CREATOR_PROPERTIES)
			.build();
	}

	/**
	 * Writes a state as JSON.
	 *
	 * @param state the state of a reducer, a record
	 * @return JSON with the name and the components of the state
	 */
	public String write(final Object state) {

		final var name = Values.format(state);
		final var attributes = attributes(state);
		final var message = new LinkedHashMap<String, Object>();

		message.put(STATE, name);
		message.put(ATTRIBUTES, attributes);

		return mapper.writeValueAsString(message);
	}

	/**
	 * Reads a state from JSON.
	 *
	 * @param reduction the reducer, which knows its states
	 * @param raw JSON written by {@link #write(Object)}, also by an older version of the application
	 * @return The state, empty for a state with {@link Transient}, which does not come back
	 * @throws IllegalArgumentException when the text is not such a JSON, when the reducer has no
	 *             state with this name, or when the record does not accept its components
	 */
	Optional<Object> read(final Reduction reduction, final String raw) {

		final var message = parse(raw);
		final var name = message
			.path(STATE)
			.stringValue(null);

		if (name == null) {
			throw new IllegalArgumentException("Expected JSON with a state but got '%s'".formatted(raw));
		}

		final var state = reduction
			.findState(name)
			.orElseThrow(() -> new IllegalArgumentException("Unknown state %s, expected one of %s"
				.formatted(name, reduction.stateNames())));

		if (!state.persistent()) {
			return Optional.empty();
		}

		final var attributes = message.path(ATTRIBUTES);

		return Optional.of(create(state, attributes));
	}

	/**
	 * Converts the components of a state to JSON. When a component has no JSON form, the state is
	 * written without attributes, because the name alone is enough to keep a pump stopped.
	 *
	 * @param state the state of a reducer
	 * @return JSON object with the components
	 */
	private Object attributes(final Object state) {
		try {
			return mapper.<JsonNode> valueToTree(state);
		} catch (final JacksonException e) {

			Log.warnf(e, """
				State %s has a component that cannot be written as JSON, so the state is visible \
				in Home Assistant without attributes, and after a restart its components are null.""",
				state);

			return Map.of();
		}
	}

	/**
	 * Parses the message.
	 *
	 * @param raw the text
	 * @return The parsed JSON
	 * @throws IllegalArgumentException when the text is not JSON
	 */
	private JsonNode parse(final String raw) {
		try {
			return mapper.readTree(raw);
		} catch (final JacksonException e) {
			throw new IllegalArgumentException("Expected JSON with a state but got '%s'".formatted(raw), e);
		}
	}

	/**
	 * Creates a state from its attributes.
	 *
	 * @param state the state to create
	 * @param attributes the components, a node that is not an object counts as no components
	 * @return New state
	 * @throws IllegalArgumentException when the record does not accept the components
	 */
	private Object create(final ReducerState state, final JsonNode attributes) {

		final var components = attributes.isObject() ? attributes : mapper.createObjectNode();

		try {
			return mapper.treeToValue(components, state.type());
		} catch (final JacksonException e) {

			final var name = state.name();
			final var reason = e.getOriginalMessage();
			final var message = "State %s cannot be created from %s - %s".formatted(name, attributes, reason);

			throw new IllegalArgumentException(message, e);
		}
	}
}
