package com.github.sarxos.ha.deployment.panel;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.runtime.PanelConfig;

import io.quarkus.runtime.LaunchMode;


/**
 * Dev mode and tests always have the service panel. A production build has it only when
 * {@code ha.panel.always-include} is true.
 */
class IsPanelIncludedTest {

	private static final PanelConfig ALWAYS_INCLUDE = () -> true;

	private static final PanelConfig DEFAULT = () -> false;

	@Test
	void test_includesInDevMode() {

		final var condition = new IsPanelIncluded(LaunchMode.DEVELOPMENT, DEFAULT);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_includesInTests() {

		final var condition = new IsPanelIncluded(LaunchMode.TEST, DEFAULT);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_excludesFromProductionByDefault() {

		final var condition = new IsPanelIncluded(LaunchMode.NORMAL, DEFAULT);

		assertThat(condition.getAsBoolean()).isFalse();
	}

	@Test
	void test_includesInProductionWhenAsked() {

		final var condition = new IsPanelIncluded(LaunchMode.NORMAL, ALWAYS_INCLUDE);

		assertThat(condition.getAsBoolean()).isTrue();
	}
}
