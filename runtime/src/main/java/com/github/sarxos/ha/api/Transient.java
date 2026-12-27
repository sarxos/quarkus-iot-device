package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;


/**
 * Marks a value that does not survive a restart of the application. After a restart it starts
 * again from its initial value, whatever it was before.
 * <p>
 * By default every entity set by a human, a {@link Switch} or a {@link Numeric}, survives a
 * restart (see {@link Persistent}). It gets back the value it had before, usually from the state
 * retained by the MQTT broker. This is what you want for a setting, such as an eco mode or a
 * threshold, but not for a switch that drives hardware. A relay is OFF while the application is
 * down, and a pump switch that came back ON would start the pump by itself after a power failure.
 * Mark such a switch with this annotation, and it starts OFF after every restart:
 *
 * <pre>
 * &#64;Transient(why = "The pump must never start by itself after a power failure")
 * &#64;Switch(name = "Water supply")
 * State&lt;Boolean&gt; waterSupply;
 * </pre>
 *
 * On a record, the annotation marks a state of a {@link Reducer} that does not survive a restart.
 * When the application stops in this state, the reducer starts again from its initial state, and
 * the logic decides anew:
 *
 * <pre>
 * &#64;Transient(why = "The pump must never start by itself after a restart")
 * record Running(Instant since) implements Pump {}
 * </pre>
 *
 * The build fails when the annotation stands:
 * <ul>
 * <li>together with {@link Persistent},</li>
 * <li>on a read-only entity, a {@link Sensor} or a {@link BinarySensor}, because no human sets it,
 * and the framework or the device sets its value again after a restart,</li>
 * <li>on an entity with {@link Reducer.When}, because its value comes from the state of the
 * reducer, and that state decides about the restart,</li>
 * <li>on a field that is not an entity,</li>
 * <li>on a type that is not a state of a reducer.</li>
 * </ul>
 * The Java keyword {@code transient} on an entity field fails the build too, with a hint to use
 * this annotation. One meaning gets one way to write it.
 * <p>
 * Other libraries have an annotation with the same simple name, for example
 * {@code jakarta.persistence.Transient}. When a device class needs both, write the full name of one
 * of them.
 *
 * @see Persistent
 */
@Documented
@Retention(RUNTIME)
@Target({ TYPE, FIELD })
public @interface Transient {

	/**
	 * Why this value must not survive a restart, for example {@code "The pump must never start by
	 * itself after a power failure"}. Optional. It is written for the next developer who reads the
	 * device class and wonders whether the annotation can go, and has no effect on the behavior.
	 *
	 * @return Reason of the annotation, empty when not given
	 */
	String why() default "";
}
