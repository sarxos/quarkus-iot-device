package com.github.sarxos.ha.ws;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;


/**
 * A browser page may open the device endpoint only from the own host or from an allowed origin.
 */
class OriginRuleTest {

	private static final OriginRule OWN_HOST_ONLY = OriginRule.of(Optional.empty());

	private static final OriginRule WITH_HA = OriginRule.of(Optional.of(List.of("https://HA.example.com")));

	@Test
	void test_allowsClientWithoutOrigin() {
		assertThat(OWN_HOST_ONLY.allows(null, "barrel.local:8080")).isTrue();
	}

	@Test
	void test_allowsPageOfOwnHost() {
		assertThat(OWN_HOST_ONLY.allows("http://barrel.local:8080", "barrel.local:8080")).isTrue();
	}

	@Test
	void test_allowsOwnHostWithDefaultPort() {
		assertThat(OWN_HOST_ONLY.allows("http://barrel.local", "barrel.local")).isTrue();
		assertThat(OWN_HOST_ONLY.allows("http://barrel.local", "barrel.local:80")).isTrue();
	}

	@Test
	void test_allowsOwnHostBehindProxyWithTls() {
		assertThat(OWN_HOST_ONLY.allows("https://barrel.example.com", "barrel.example.com")).isTrue();
	}

	@Test
	void test_comparesHostIgnoringCase() {
		assertThat(OWN_HOST_ONLY.allows("http://Barrel.Local:8080", "barrel.local:8080")).isTrue();
	}

	@Test
	void test_rejectsPageOfOtherHost() {
		assertThat(OWN_HOST_ONLY.allows("https://evil.example.com", "barrel.local:8080")).isFalse();
	}

	@Test
	void test_rejectsPageOfOwnHostOnOtherPort() {
		assertThat(OWN_HOST_ONLY.allows("http://barrel.local:9000", "barrel.local:8080")).isFalse();
	}

	@Test
	void test_rejectsSandboxedPage() {
		assertThat(OWN_HOST_ONLY.allows("null", "barrel.local:8080")).isFalse();
	}

	@Test
	void test_rejectsPageWhenHostIsMissing() {
		assertThat(OWN_HOST_ONLY.allows("http://barrel.local:8080", null)).isFalse();
	}

	@Test
	void test_allowsConfiguredOrigin() {
		assertThat(WITH_HA.allows("https://ha.example.com", "barrel.local:8080")).isTrue();
		assertThat(WITH_HA.allows("https://ha.example.com:443", "barrel.local:8080")).isTrue();
	}

	@Test
	void test_rejectsConfiguredHostWithOtherScheme() {
		assertThat(WITH_HA.allows("http://ha.example.com", "barrel.local:8080")).isFalse();
	}
}
