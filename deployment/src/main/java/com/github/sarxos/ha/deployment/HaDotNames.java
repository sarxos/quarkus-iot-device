package com.github.sarxos.ha.deployment;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.jboss.jandex.DotName;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Persistent;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.runtime.EntityKind;

import jakarta.enterprise.context.Eager;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.enterprise.inject.Produces;
import tools.jackson.databind.annotation.JsonSerialize;


/**
 * Names of the types the extension looks for in the index.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class HaDotNames {

	/**
	 * Annotation marking a device class.
	 */
	static final DotName HA_DEVICE = DotName.createSimple(HaDevice.class);

	/**
	 * Annotation declaring a sensor entity.
	 */
	static final DotName SENSOR = DotName.createSimple(Sensor.class);

	/**
	 * Annotation declaring a binary sensor entity.
	 */
	static final DotName BINARY_SENSOR = DotName.createSimple(BinarySensor.class);

	/**
	 * Annotation declaring a switch entity.
	 */
	static final DotName SWITCH = DotName.createSimple(Switch.class);

	/**
	 * Annotation declaring a number entity.
	 */
	static final DotName NUMERIC = DotName.createSimple(Numeric.class);

	/**
	 * Policy annotation of a read-only entity that the framework reads every period.
	 */
	static final DotName SAMPLING = DotName.createSimple(Sampling.class);

	/**
	 * Policy annotation of a sensor method that the framework computes from other entities.
	 */
	static final DotName COMPUTING = DotName.createSimple(Computing.class);

	/**
	 * The reducer annotation {@code @Reducer}, on the method with the logic of a device.
	 */
	static final DotName REDUCER = DotName.createSimple(Reducer.class);

	/**
	 * The annotation {@code @Reducer.When}, on an entity that shows one state of the reducer.
	 */
	static final DotName WHEN = DotName.createSimple(Reducer.When.class);

	/**
	 * Annotation marking a value that starts from its initial value after a restart.
	 */
	static final DotName TRANSIENT = DotName.createSimple(Transient.class);

	/**
	 * Annotation marking a value that gets back its value from before a restart. It is the default
	 * for switches and numbers.
	 */
	static final DotName PERSISTENT = DotName.createSimple(Persistent.class);

	/**
	 * Annotations that decide whether a value survives a restart, in a fixed order, so the build
	 * reports problems in the same order every time.
	 */
	static final List<DotName> PERSISTENCE_ANNOTATIONS = List.of(TRANSIENT, PERSISTENT);

	/**
	 * The type of a reducer parameter that gets the time of the step.
	 */
	static final DotName INSTANT = DotName.createSimple(Instant.class);

	/**
	 * The root class of all types. It is the value type of an entity without a class value type,
	 * and the parameter type of a lambda written without a type.
	 */
	static final DotName OBJECT = DotName.createSimple(Object.class);

	/**
	 * Policy annotations, which tell when the framework gets the value of a read-only entity.
	 */
	static final List<DotName> POLICY_ANNOTATIONS = List.of(SAMPLING, COMPUTING);

	/**
	 * Event qualifier selecting the changes of one entity.
	 */
	static final DotName ENTITY = DotName.createSimple(Entity.class);

	/**
	 * Type of entity fields.
	 */
	static final DotName STATE = DotName.createSimple(State.class);

	/**
	 * Type of change events.
	 */
	static final DotName CHANGED = DotName.createSimple(Changed.class);

	/**
	 * Synchronous observer parameter annotation.
	 */
	static final DotName OBSERVES = DotName.createSimple(Observes.class);

	/**
	 * Asynchronous observer parameter annotation.
	 */
	static final DotName OBSERVES_ASYNC = DotName.createSimple(ObservesAsync.class);

	/**
	 * Producer annotation. Producer methods of entities carry entity annotations as qualifiers, but
	 * they are not entities.
	 */
	static final DotName PRODUCES = DotName.createSimple(Produces.class);

	/**
	 * Annotation of beans that the container creates at start (CDI 5).
	 */
	static final DotName EAGER = DotName.createSimple(Eager.class);

	/**
	 * Jackson annotation naming a JSON property. It represents the core Jackson annotations, shared
	 * by Jackson 2 and 3.
	 */
	static final DotName JSON_PROPERTY = DotName.createSimple(JsonProperty.class);

	/**
	 * Jackson annotation selecting a serializer. It represents the databind annotations of Jackson
	 * 3.
	 */
	static final DotName JSON_SERIALIZE = DotName.createSimple(JsonSerialize.class);

	/**
	 * Entity annotations in a fixed order, so the build reports problems in the same order every
	 * time. The state of a reducer is an entity too, declared by a method with {@code @Reducer}.
	 */
	static final List<DotName> ENTITY_ANNOTATIONS = List.of(SENSOR, BINARY_SENSOR, SWITCH, NUMERIC, REDUCER);

	/**
	 * Annotations of read-only entities, which the device sets and no human sets.
	 */
	static final List<DotName> SENSORS = List.of(SENSOR, BINARY_SENSOR);

	/**
	 * Entity annotations and the kinds of entities they declare.
	 */
	static final Map<DotName, EntityKind> ENTITY_KINDS = Map.of(
		SENSOR, EntityKind.SENSOR,
		BINARY_SENSOR, EntityKind.BINARY_SENSOR,
		SWITCH, EntityKind.SWITCH,
		NUMERIC, EntityKind.NUMERIC,
		REDUCER, EntityKind.REDUCER);

	/**
	 * Packages of Jackson annotations. They come from real annotation classes, so a package move in
	 * Jackson breaks the compilation and not the native image. Annotation names in the index are
	 * also Jandex names, so the comparison uses one normalised form.
	 */
	static final List<DotName> JACKSON_PACKAGES = List.of(
		JSON_PROPERTY.packagePrefixName(),
		JSON_SERIALIZE.packagePrefixName());

	private HaDotNames() {
		// Constants holder only, never instantiated.
	}
}
