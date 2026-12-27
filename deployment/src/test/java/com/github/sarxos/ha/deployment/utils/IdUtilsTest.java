package com.github.sarxos.ha.deployment.utils;

import static com.github.sarxos.ha.deployment.utils.IdUtils.MAX_LENGTH;
import static com.github.sarxos.ha.deployment.utils.IdUtils.isValidId;
import static com.github.sarxos.ha.deployment.utils.IdUtils.suggestId;
import static org.apache.commons.lang3.StringUtils.repeat;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;


/**
 * Identifiers are words of lower case ASCII letters and digits joined with single underscores. A
 * suggestion for an invalid identifier is close to what Home Assistant makes from a name. Polish,
 * German and Czech letters lose their accents. Cyrillic and Chinese letters have no Latin form
 * here, so the suggestion keeps only the rest. Chinese letters are written as escapes
 * ({@code \}{@code u6c34}{@code \}{@code u6cf5} means "water pump"), so the source needs no Chinese
 * font.
 */
class IdUtilsTest {

	@ParameterizedTest
	@ValueSource(strings = { "tank", "tank_01", "liquid_level", "a1_b2_c3" })
	void test_acceptsValidId(final String id) {
		assertThat(isValidId(id)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"",
		"Tank",
		"tank-01",
		"_tank",
		"tank_",
		"tank__01",
		"ciśnienie",
		"tank 01",
		"größe",
		"čerpadlo",
		"насос",
		"\u6c34\u6cf5"
	})
	void test_rejectsInvalidId(final String id) {
		assertThat(isValidId(id)).isFalse();
	}

	@Test
	void test_acceptsIdOfMaxLength() {

		final var longest = repeat('a', MAX_LENGTH);
		final var tooLong = longest + "a";

		assertThat(isValidId(longest)).isTrue();
		assertThat(isValidId(tooLong)).isFalse();
		assertThat(suggestId(tooLong)).isEqualTo(longest);
	}

	@Test
	void test_suggestionOfCutIdEndsWithLetter() {

		final var cutAtUnderscore = repeat('a', MAX_LENGTH - 1) + "_b";

		assertThat(suggestId(cutAtUnderscore)).isEqualTo(repeat('a', MAX_LENGTH - 1));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"Garden-Pump 2 | garden_pump_2",
		"żarówka       | zarowka",
		"łódź_ćma      | lodz_cma",
		"Größe         | grosse",
		"ÜBERGRÖẞE     | ubergrosse",
		"Žluťoučký kůň | zlutoucky_kun",
		"Čerpadlo-Řídící | cerpadlo_ridici",
		"Насос         | id",
		"насос_2       | 2",
		"\u6c34\u6cf5 | id",
		"pump_\u6c34\u6cf5 | pump",
		"_tank_        | tank",
		"tank__01      | tank_01",
		"---           | id"
	})
	void test_suggestsValidId(final String id, final String expected) {

		final var suggestion = suggestId(id);

		assertThat(suggestion).isEqualTo(expected);
		assertThat(isValidId(suggestion)).isTrue();
	}
}
