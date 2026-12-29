package com.github.sarxos.ha.deployment.panel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.runtime.PanelConfig;
import com.github.sarxos.ha.runtime.WebSocketConfig;

import io.quarkus.runtime.LaunchMode;


/**
 * Dev mode and tests have the service panel. A production build has it only when
 * {@code quarkus.iot-device.panel.always-include} is true. Without the WebSocket endpoint no build
 * has it.
 */
class IsPanelIncludedTest {

	private static final PanelConfig ALWAYS_INCLUDE = () -> true;

	private static final PanelConfig DEFAULT = () -> false;

	private static final WebSocketConfig WS_DEFAULT = new WsSettings(Optional.empty());

	private static final WebSocketConfig WS_DISABLED = new WsSettings(Optional.of(false));

	/**
	 * Settings of the WebSocket endpoint with a chosen value of {@code enabled}.
	 *
	 * @param enabled whether the application has the endpoint, empty for the default
	 */
	private record WsSettings(Optional<Boolean> enabled) implements WebSocketConfig {

		/**
		 * Anonymous users are not allowed, this test does not use it.
		 *
		 * @return False
		 */
		@Override
		public boolean allowAnonymous() {
			return false;
		}
	}

	@Test
	void test_includesInDevMode() {

		final var condition = new IsPanelIncluded(LaunchMode.DEVELOPMENT, DEFAULT, WS_DEFAULT);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_includesInTests() {

		final var condition = new IsPanelIncluded(LaunchMode.TEST, DEFAULT, WS_DEFAULT);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_excludesFromProductionByDefault() {

		final var condition = new IsPanelIncluded(LaunchMode.NORMAL, DEFAULT, WS_DEFAULT);

		assertThat(condition.getAsBoolean()).isFalse();
	}

	@Test
	void test_includesInProductionWhenAsked() {

		final var condition = new IsPanelIncluded(LaunchMode.NORMAL, ALWAYS_INCLUDE, WS_DEFAULT);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_excludesFromDevModeWithoutWebSocket() {

		final var condition = new IsPanelIncluded(LaunchMode.DEVELOPMENT, DEFAULT, WS_DISABLED);

		assertThat(condition.getAsBoolean()).isFalse();
	}
}
