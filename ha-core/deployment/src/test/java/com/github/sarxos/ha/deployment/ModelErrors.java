package com.github.sarxos.ha.deployment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.github.sarxos.ha.deployment.errors.ModelException;


/**
 * Assertions on a failed build. ArC collects all validation errors into one deployment exception,
 * as its cause or as suppressed exceptions, so the helpers search the whole tree.
 */
final class ModelErrors {

	private ModelErrors() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Expects the build to fail with an error of the given type whose message contains all
	 * fragments.
	 *
	 * @param type the expected error type
	 * @param fragments texts the message must contain
	 * @return Assertion for {@code QuarkusExtensionTest.assertException}
	 */
	static Consumer<Throwable> expect(final Class<? extends ModelException> type, final String... fragments) {
		return failure -> assertError(failure, type, fragments);
	}

	/**
	 * Finds all model errors in a failure.
	 *
	 * @param failure the build failure
	 * @return Model errors, in the order found
	 */
	static List<ModelException> all(final Throwable failure) {

		final var errors = new ArrayList<ModelException>();

		collect(failure, errors);

		return errors;
	}

	private static void assertError(
		final Throwable failure,
		final Class<? extends ModelException> type,
		final String... fragments) {

		final var matching = all(failure)
			.stream()
			.filter(type::isInstance)
			.toList();

		assertFalse(matching.isEmpty(), () -> "Expected " + type.getSimpleName() + " in " + failure);

		final var message = matching
			.getFirst()
			.getMessage();

		for (final var fragment : fragments) {
			assertTrue(message.contains(fragment), () -> "Expected '" + fragment + "' in: " + message);
		}
	}

	private static void collect(final Throwable failure, final List<ModelException> errors) {

		if (failure == null) {
			return;
		}
		if (failure instanceof ModelException error) {
			errors.add(error);
		}

		for (final var suppressed : failure.getSuppressed()) {
			collect(suppressed, errors);
		}

		collect(failure.getCause(), errors);
	}
}
