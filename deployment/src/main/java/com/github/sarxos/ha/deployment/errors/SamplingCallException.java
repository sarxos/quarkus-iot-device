package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.MethodInfo;


/**
 * Error thrown when a computed sensor calls a sampling sensor method. This is bad for two reasons:
 * <ul>
 * <li>The value gets outdated. Framework computes a computed sensor again only when a
 * {@code State} field it reads changes. A method call is not a read of a {@code State} field, so
 * the framework does not track it. Therefore, when the sampling sensor changes, the computed
 * sensor keeps its old value.</li>
 * <li>The application can stop. A sampling method often reads GPIO or a serial port, and this can
 * be slow. A computed sensor runs under the registry lock, so all other work waits until the read
 * ends.</li>
 * </ul>
 * To fix it, save the value from the sampling sensor in a {@code @Sensor State} field, and read
 * the field in the computed sensor. Or add {@code every} to the computed sensor, so it becomes a
 * sampling sensor.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class SamplingCallException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	private SamplingCallException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception.
	 *
	 * @param computed the computed sensor method
	 * @param sampling the sampling sensor method, for example {@code Tank#level()}
	 * @param path the chain of calls, one indented line per step like in a stack trace
	 * @return New exception
	 */
	public static SamplingCallException of(
		final MethodInfo computed,
		final String sampling,
		final String path) {

		final var sensor = describe(computed);
		final var message = """
			Computed sensor %s calls sampling sensor %s:
			%s
			The framework computes \
			a computed sensor again only when a State field it reads changes, so this sensor \
			does not follow the sampling sensor. Keep the value in a @Sensor State field and \
			read the field, or add every to the computed sensor.""".formatted(sensor, sampling, path);

		return new SamplingCallException(message);
	}
}
