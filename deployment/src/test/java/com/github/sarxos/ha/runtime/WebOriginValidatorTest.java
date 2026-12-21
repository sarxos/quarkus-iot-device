package com.github.sarxos.ha.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;


class WebOriginValidatorTest {

	/**
	 * Validator under test. It does not use the context.
	 */
	private final WebOriginValidator validator = new WebOriginValidator();

	@ParameterizedTest
	@ValueSource(strings = {
		"https://ha.example.com",
		"http://192.168.1.50:8080",
		"HTTPS://HA.example.com:443",
		"http://[::1]:8080",
		"http://localhost:1",
		"http://localhost:65535"
	})
	void test_acceptsOrigin(final String value) {
		assertThat(validator.isValid(value, null)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"ha.example.com",
		"ha.example.com/lovelace",
		"https://ha.example.com/",
		"https://ha.example.com/lovelace",
		"https://ha.example.com?x=1",
		"https://ha.example.com#top",
		"https://user@ha.example.com",
		"https://ha.example.com:0",
		"https://ha.example.com:99999",
		"ftp://ha.example.com",
		"https://bad_host.example.com",
		"null",
		"https://ha example.com"
	})
	void test_rejectsValueThatIsNotOrigin(final String value) {
		assertThat(validator.isValid(value, null)).isFalse();
	}

	@Test
	void test_acceptsNull() {
		assertThat(validator.isValid(null, null)).isTrue();
	}
}
