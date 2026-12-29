package com.github.sarxos.ha.deployment.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.runtime.PanelConfig;
import com.github.sarxos.ha.runtime.WebSocketConfig;

import io.quarkus.runtime.LaunchMode;


/**
 * Dev mode and tests have the device endpoint by default. A production build has it only when the
 * application or the service panel needs it. A set {@code quarkus.iot-device.ws.enabled} decides
 * for every mode.
 */
class IsWebSocketEnabledTest {

	private static final PanelConfig NO_PANEL = () -> false;

	private static final PanelConfig PANEL = () -> true;

	private static final WebSocketConfig DEFAULT = new Settings(Optional.empty());

	private static final WebSocketConfig ENABLED = new Settings(Optional.of(true));

	private static final WebSocketConfig DISABLED = new Settings(Optional.of(false));

	/**
	 * Settings of the endpoint with a chosen value of {@code enabled}.
	 *
	 * @param enabled whether the application has the endpoint, empty for the default
	 */
	private record Settings(Optional<Boolean> enabled) implements WebSocketConfig {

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

		final var condition = new IsWebSocketEnabled(LaunchMode.DEVELOPMENT, DEFAULT, NO_PANEL);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_includesInTests() {

		final var condition = new IsWebSocketEnabled(LaunchMode.TEST, DEFAULT, NO_PANEL);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_excludesFromProductionByDefault() {

		final var condition = new IsWebSocketEnabled(LaunchMode.NORMAL, DEFAULT, NO_PANEL);

		assertThat(condition.getAsBoolean()).isFalse();
	}

	@Test
	void test_includesInProductionForPageOfApplication() {

		final var condition = new IsWebSocketEnabled(LaunchMode.NORMAL, ENABLED, NO_PANEL);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_includesInProductionForPanel() {

		final var condition = new IsWebSocketEnabled(LaunchMode.NORMAL, DEFAULT, PANEL);

		assertThat(condition.getAsBoolean()).isTrue();
	}

	@Test
	void test_excludesFromDevModeWhenDisabled() {

		final var condition = new IsWebSocketEnabled(LaunchMode.DEVELOPMENT, DISABLED, NO_PANEL);

		assertThat(condition.getAsBoolean()).isFalse();
	}

	@Test
	void test_excludesFromProductionWhenDisabledEvenForPanel() {

		final var condition = new IsWebSocketEnabled(LaunchMode.NORMAL, DISABLED, PANEL);

		assertThat(condition.getAsBoolean()).isFalse();
	}
}
