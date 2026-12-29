package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;


/**
 * Marks a read-only entity whose value the framework reads every period. It goes on a
 * {@link Sensor} or {@link BinarySensor} next to the entity annotation, which describes the entity
 * for Home Assistant.
 * <p>
 * On a field, the initial value tells where the values come from:
 *
 * <pre>
 * &#64;Sampling(every = "1s")
 * &#64;BinarySensor(
 * 	name = "Leak",
 * 	deviceClass = MOISTURE)
 * State&lt;Boolean&gt; leak = Source.of(MoistureProbe::isWet);
 * </pre>
 *
 * On a method, the body reads the value. A call of the method from any other place returns the
 * last value of the entity, so it never reads the hardware again:
 *
 * <pre>
 * &#64;Sampling(every = "30s")
 * &#64;Sensor(
 * 	name = "Air temperature",
 * 	unit = "°C")
 * double airTemperature() {
 * 	return thermometer.read();
 * }
 * </pre>
 *
 * The entity has no value until the first successful read, and Home Assistant displays it as
 * unknown. {@link State#get()} returns {@code null} then, also for a {@link BinarySensor}. The
 * rules of the device ({@code @AssertTrue}) run at start, before that read, so a rule that reads a
 * sampled entity must expect it.
 * <p>
 * A sensor method has either this annotation or {@link Computing}. A method without both, or with
 * both, fails the build.
 *
 * @see Computing
 * @see Source
 */
@Documented
@Retention(RUNTIME)
@Target({ FIELD, METHOD })
public @interface Sampling {

	/**
	 * How often the framework reads the value, for example {@code 1s}, {@code 5m} or {@code PT1H}.
	 * The format is the same as in {@code @Scheduled(every = ...)}. The period is rounded down to
	 * whole tick periods ({@code quarkus.iot-device.tick.period}). A period that is not positive
	 * fails the build.
	 * <p>
	 * The framework also reads the source once out of the period: when an override of the entity
	 * is released, so that the value after the release is fresh. A source that computes a rate
	 * from the time since its last reading must measure that time itself, for example with
	 * {@link TimeService}, and not assume one period.
	 *
	 * @return Period between readings
	 */
	String every();
}
