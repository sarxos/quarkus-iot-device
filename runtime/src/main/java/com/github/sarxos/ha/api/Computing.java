package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;


/**
 * Tells that the framework computes the value of a read-only entity from other entities of the
 * device. It goes on a {@link Sensor} or {@link BinarySensor} method next to the entity
 * annotation, which describes the entity for Home Assistant:
 *
 * <pre>
 * &#64;Computing
 * &#64;Sensor(
 * 	name = "Volume",
 * 	unit = "L")
 * double volume() {
 * 	return AREA * liquidLevel.get();
 * }
 * </pre>
 *
 * The framework records which entities the method reads, and computes the method again when one
 * of them changes. A call of the method from any other place returns the last value of the entity.
 * The method must be fast and must not read hardware, files or the network, because it runs under
 * the registry lock and nobody tracks such reads.
 * <p>
 * A sensor method has either this annotation or {@link Sampling}. A method without both, or with
 * both, fails the build.
 *
 * @author Bartosz Firyn (sarxos)
 * @see Sampling
 */
@Documented
@Retention(RUNTIME)
@Target(METHOD)
public @interface Computing {
}
