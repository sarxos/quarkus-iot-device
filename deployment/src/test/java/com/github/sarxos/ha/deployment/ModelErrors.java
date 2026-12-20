package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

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
	 * Expects the build to fail with errors of the given type, where every fragment is in the
	 * message of at least one of them. Use it when one build reports several errors of one type.
	 *
	 * @param type the expected error type
	 * @param fragments texts that some message must contain
	 * @return Assertion for {@code QuarkusExtensionTest.assertException}
	 */
	static Consumer<Throwable> expectAll(final Class<? extends ModelException> type, final String... fragments) {
		return failure -> assertErrors(failure, type, fragments);
	}

	/**
	 * Expects that no error of the given type has the fragment in its message. Combine it with
	 * {@link #expectAll(Class, String...)} to check that a valid declaration in the same build
	 * gives no error.
	 *
	 * @param type the error type
	 * @param fragment text that no message may contain
	 * @return Assertion for {@code QuarkusExtensionTest.assertException}
	 */
	static Consumer<Throwable> expectNone(final Class<? extends ModelException> type, final String fragment) {
		return failure -> assertNoError(failure, type, fragment);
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

		assertThat(matching)
			.as(() -> "Expected " + type.getSimpleName() + " in " + failure)
			.isNotEmpty();

		final var message = matching
			.getFirst()
			.getMessage();

		for (final var fragment : fragments) {
			assertThat(message).contains(fragment);
		}
	}

	/**
	 * Asserts that no error of the given type has the fragment in its message.
	 *
	 * @param failure the build failure
	 * @param type the error type
	 * @param fragment text that no message may contain
	 */
	private static void assertNoError(
		final Throwable failure,
		final Class<? extends ModelException> type,
		final String fragment) {

		final var messages = all(failure)
			.stream()
			.filter(type::isInstance)
			.map(ModelException::getMessage)
			.toList();

		assertThat(messages)
			.as(() -> "Expected no '" + fragment + "' in: " + messages)
			.noneMatch(message -> message.contains(fragment));
	}

	private static void assertErrors(
		final Throwable failure,
		final Class<? extends ModelException> type,
		final String... fragments) {

		final var messages = all(failure)
			.stream()
			.filter(type::isInstance)
			.map(ModelException::getMessage)
			.toList();

		assertThat(messages)
			.as(() -> "Expected " + type.getSimpleName() + " in " + failure)
			.isNotEmpty();

		for (final var fragment : fragments) {
			assertThat(messages)
				.as(() -> "Expected '" + fragment + "' in one of: " + messages)
				.anyMatch(message -> message.contains(fragment));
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
