package com.github.sarxos.ha.deployment.utils;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;


/**
 * A message has every value in its place, and a mistake in the template does not reach the device
 * author.
 */
class MessageUtilsTest {

	@Test
	void test_putsValuesInPlaces() {

		final var message = substitute(
			"${entity} of ${device} has step ${step}. Change ${entity}.",
			Map.of("device", "Tank", "entity", "level", "step", 0));

		assertThat(message).isEqualTo("level of Tank has step 0. Change level.");
	}

	@Test
	void test_rejectsPlaceholderWithoutValue() {
		assertThatThrownBy(() -> substitute("Change ${entity}.", Map.of("device", "Tank")))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("entity");
	}

	@Test
	void test_keepsPlaceholderInValue() {

		final var message = substitute(
			"Wrong id ${id}.",
			Map.of("id", "${other}", "other", "tank"));

		assertThat(message).isEqualTo("Wrong id ${other}.");
	}

	@Test
	void test_keepsEscapedPlaceholder() {
		assertThat(substitute("Write $${id}.", Map.of("id", "tank"))).isEqualTo("Write ${id}.");
	}
}
