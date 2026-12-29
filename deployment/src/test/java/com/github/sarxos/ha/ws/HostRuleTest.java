package com.github.sarxos.ha.ws;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;


class HostRuleTest {

	/**
	 * Rule with one configured public host name.
	 */
	private final HostRule rule = HostRule.of(Optional.of(List.of("Barrel.Example.com")));

	@Test
	void test_allowsIpv4Address() {
		assertThat(rule.allows("192.168.1.50:8080")).isTrue();
	}

	@Test
	void test_allowsIpv6Address() {
		assertThat(rule.allows("[::1]:8080")).isTrue();
	}

	@Test
	void test_allowsLocalhost() {
		assertThat(rule.allows("localhost:8080")).isTrue();
	}

	@Test
	void test_allowsNameWithoutDot() {
		assertThat(rule.allows("barrel-guardian")).isTrue();
	}

	@Test
	void test_allowsPrivateSuffix() {
		assertThat(rule.allows("barrel.local:8080")).isTrue();
		assertThat(rule.allows("barrel.home.arpa")).isTrue();
		assertThat(rule.allows("BARREL.LAN")).isTrue();
	}

	@Test
	void test_allowsConfiguredNameInAnyCase() {
		assertThat(rule.allows("barrel.example.COM:443")).isTrue();
	}

	@Test
	void test_rejectsPublicName() {
		assertThat(rule.allows("evil.example.com:8080")).isFalse();
	}

	@Test
	void test_rejectsPublicNameThatEndsLikePrivateWord() {
		assertThat(rule.allows("mylocal.example.com")).isFalse();
		assertThat(rule.allows("evillocal.com")).isFalse();
	}

	@Test
	void test_rejectsMissingOrInvalidHost() {
		assertThat(rule.allows(null)).isFalse();
		assertThat(rule.allows(" ")).isFalse();
		assertThat(rule.allows("bad host")).isFalse();
	}
}
