package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;


/**
 * Marks a value that survives a restart of the application. After a restart it gets back the
 * value it had before, for example from the state that the MQTT broker retains.
 * <p>
 * This is the default for every entity set by a human, a {@link Switch} or a {@link Numeric}, so
 * the annotation is never required. Write it when you want to state the intent explicitly, the
 * same way some people write {@code @Inject} on a field with a different qualifier already
 * present in Quarkus:
 *
 * <pre>
 * &#64;Persistent(why = "Home Assistant automations switch the eco mode at night")
 * &#64;Switch(name = "Eco mode")
 * State&lt;Boolean&gt; ecoMode;
 * </pre>
 *
 * Use {@link Transient} for a value that must start again from its initial value after each
 * restart, for example a switch that drives a relay.
 * <p>
 * On a record, the annotation marks a state of a {@link Reducer} that survives a restart, for
 * example a tripped pump. This is the default for a state too. The state comes back with its
 * components, so the time of the failure is still known.
 * <p>
 * The build fails when the annotation stands:
 * <ul>
 * <li>together with {@link Transient},</li>
 * <li>on a read-only entity, a {@link Sensor} or a {@link BinarySensor}, because no human sets it,
 * and the framework or the device sets its value again after a restart,</li>
 * <li>on an entity with {@link Reducer.When}, because its value comes from the state of the
 * reducer, and that state decides about the restart,</li>
 * <li>on a field that is not an entity,</li>
 * <li>on a type that is not a state of a reducer.</li>
 * </ul>
 *
 * @see Transient
 */
@Documented
@Retention(RUNTIME)
@Target({ TYPE, FIELD })
public @interface Persistent {

	/**
	 * Why this value must survive a restart, for example {@code "Home Assistant automations switch
	 * the eco mode at night"}. Optional. It is written for the next developer who reads the device
	 * class and wonders whether the annotation can go, and has no effect on the behavior.
	 *
	 * @return Reason of the annotation, empty when not given
	 */
	String why() default "";
}
