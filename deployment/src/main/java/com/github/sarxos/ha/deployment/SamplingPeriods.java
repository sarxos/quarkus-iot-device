package com.github.sarxos.ha.deployment;

import static org.apache.commons.lang3.StringUtils.isBlank;

import java.time.Duration;
import java.util.Optional;

import io.quarkus.runtime.configuration.DurationConverter;


/**
 * Reads periods of read-only entities, declared in {@code @Sampling(every = ...)}. The format is
 * the same as in {@code @Scheduled(every = ...)}, for example {@code 60s}, {@code 5m} or
 * {@code PT1H}.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SamplingPeriods {

	private SamplingPeriods() {
		// Yet another static class.
	}

	/**
	 * Reads a period.
	 *
	 * @param every the period as written in the annotation
	 * @return The period, empty when it is blank, not a period, zero or negative
	 */
	static Optional<Duration> parse(final String every) {

		if (isBlank(every)) {
			return Optional.empty();
		}

		final Duration period;

		try {
			period = DurationConverter.parseDuration(every);
		} catch (final IllegalArgumentException e) {
			return Optional.empty();
		}

		if (period.isZero() || period.isNegative()) {
			return Optional.empty();
		}

		return Optional.of(period);
	}
}
