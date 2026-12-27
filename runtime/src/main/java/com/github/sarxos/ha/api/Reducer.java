package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;


/**
 * Marks the method that describes how the device behaves. The method is a reducer - it takes
 * the current state of the device and the inputs, and returns the next state. The state is a sealed
 * type, so the compiler checks that the method handles each state:
 *
 * <pre>
 * &#64;BinarySensor(
 * 	name = "Heating",
 * 	deviceClass = RUNNING)
 * &#64;When(Heater.Heating.class)
 * State&lt;Boolean&gt; heating;
 *
 * &#64;Reducer(
 * 	name = "Heater state",
 * 	initial = Heater.Idle.class)
 * Heater heaterState(
 * 		final Heater heater,
 * 		&#64;Entity(TEMPERATURE) final double temperature,
 * 		&#64;Entity(COMFORT_TEMPERATURE) final double setpoint,
 * 		&#64;Entity(HYSTERESIS) final double hysteresis) {
 *
 * 	return heater.next(temperature, setpoint, hysteresis);
 * }
 * </pre>
 *
 * The parameters of the method declare what the reducer needs:
 * <ul>
 * <li>The first parameter is the current state. Its type is the sealed type that the method
 * returns.</li>
 * <li>A parameter with {@link Entity} gets the value of that entity of the device. A primitive
 * parameter, for example {@code double}, is required: the framework does not call the method
 * while the entity has no value. A boxed parameter, for example {@code Double}, gets
 * {@code null} instead.</li>
 * <li>A parameter of type {@link java.time.Instant} without annotations gets the time of the
 * step from the {@link TimeService}. Such a reducer also runs on each {@link Tick}, because time
 * alone can change its state, for example the end of a watering after 15 minutes.</li>
 * </ul>
 * The framework calls the method after each change of an input, under the registry lock, and
 * keeps the result as the state of the device. The method must only compute the result. It must
 * not change entities or read hardware, and it must read entities only through its parameters,
 * because the framework knows only these dependencies. The framework checks the signature at
 * build time.
 * <p>
 * The state is a synthetic entity of the device. Its identifier comes from the method name in
 * snake case ({@code heaterState} gives {@code heater_state}), so an observer can watch it with
 * {@code @Observes @Entity(HEATER_STATE) Changed<Heater>}. In Home Assistant it is a diagnostic
 * sensor. Its value is the simple name of the record, for example {@code Heating}, and the
 * components of the record are its attributes. Thus each state must be a record, and no two states
 * can have the same simple name.
 * <p>
 * The state survives a restart of the application, together with its components, so a pump that
 * tripped before the restart does not start after it. Mark a state that must not come back with
 * {@link Transient}. The reducer then starts from the initial state. After a restart the framework
 * does not call the method until the device has its values from before the restart. A component
 * that the retained state does not have, because it was added to the record later, gets
 * {@code null}, or zero when it is a primitive.
 * <p>
 * A device has at most one reducer. Effects, for example a relay that follows an entity, stay
 * in observers of {@link Changed}.
 *
 * @see When
 */
@Documented
@Retention(RUNTIME)
@Target(METHOD)
public @interface Reducer {

	/**
	 * Marks a {@code State<Boolean>} entity that mirrors one state of the reducer. The entity is
	 * ON while the reducer is in the given state (the state is an instance of the class), and OFF
	 * in every other state. The framework updates the entity after each step of the reducer. Use
	 * it with a static import, as {@code @When}:
	 *
	 * <pre>
	 * &#64;BinarySensor(name = "Heating")
	 * &#64;When(Heater.Heating.class)
	 * State&lt;Boolean&gt; heating;
	 * </pre>
	 *
	 * This is how the logic of the device becomes visible in Home Assistant without any glue code.
	 * The two annotations split the job. The entity annotation ({@link BinarySensor} or
	 * {@link Switch}) defines how Home Assistant sees the entity, and {@code @When} defines where
	 * its value comes from - the state of the reducer.
	 * <p>
	 * The reducer owns the value, so the device code never sets it, and {@link State#set} on such
	 * an entity throws an exception. Change the inputs of the reducer instead. A command from Home
	 * Assistant on a {@code @Switch} does not set the entity directly either. ON asks the reducer
	 * to move to the given state, OFF asks it to go back to the initial state, and the framework
	 * refuses the command when the logic of the device would not keep that state.
	 */
	@Documented
	@Retention(RUNTIME)
	@Target(FIELD)
	@interface When {

		/**
		 * The state in which the entity is ON. It must be one of the permitted subtypes of the
		 * state type of the reducer.
		 *
		 * @return Class of the state
		 */
		Class<?> value();
	}

	/**
	 * Name of the state for people, visible in Home Assistant.
	 *
	 * @return Human readable name of the state
	 */
	String name();

	/**
	 * The state at the first start, and after a restart when the last state does not come back. It
	 * must be one of the permitted subtypes of the state type, with a constructor without
	 * parameters or with one {@link java.time.Instant} parameter, which gets the time of the start.
	 *
	 * @return Class of the initial state
	 */
	Class<?> initial();
}
