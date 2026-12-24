package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.COMPUTING;
import static com.github.sarxos.ha.deployment.HaDotNames.SAMPLING;

import java.time.Duration;
import java.util.Optional;

import org.jboss.jandex.AnnotationTarget;


/**
 * Reads the policy of a read-only entity: {@code @Sampling(every = ...)} or {@code @Computing}.
 * The policy tells when the framework gets the value, while the entity annotation describes the
 * entity for Home Assistant.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SensorPolicies {

	/**
	 * Name of the period attribute of {@code @Sampling}.
	 */
	private static final String EVERY = "every";

	private SensorPolicies() {
		// Reads annotations, keeps nothing.
	}

	/**
	 * Tells whether the field or method declares {@code @Sampling}.
	 *
	 * @param target the entity field or method
	 * @return True when the member has {@code @Sampling}
	 */
	static boolean isSampling(final AnnotationTarget target) {
		return target.hasDeclaredAnnotation(SAMPLING);
	}

	/**
	 * Tells whether the method declares {@code @Computing}.
	 *
	 * @param target the entity field or method
	 * @return True when the member has {@code @Computing}
	 */
	static boolean isComputing(final AnnotationTarget target) {
		return target.hasDeclaredAnnotation(COMPUTING);
	}

	/**
	 * Returns the period of {@code @Sampling} as written in the annotation.
	 *
	 * @param target the entity field or method
	 * @return The period, empty when the member has no {@code @Sampling}
	 */
	static Optional<String> every(final AnnotationTarget target) {

		final var sampling = target.declaredAnnotation(SAMPLING);

		if (sampling == null) {
			return Optional.empty();
		}

		final var every = sampling
			.value(EVERY)
			.asString();

		return Optional.of(every);
	}

	/**
	 * Returns the valid period of {@code @Sampling}.
	 *
	 * @param target the entity field or method
	 * @return The period, empty when the member has no {@code @Sampling} or the period is not
	 *         positive
	 */
	static Optional<Duration> period(final AnnotationTarget target) {
		return every(target).flatMap(SamplingPeriods::parse);
	}
}
