package com.github.sarxos.ha.deployment.websocket;

import java.util.List;

import org.apache.commons.lang3.BooleanUtils;

import com.github.sarxos.ha.deployment.errors.PanelWithoutWebSocketException;
import com.github.sarxos.ha.deployment.errors.UnsecuredWebSocketException;
import com.github.sarxos.ha.runtime.PanelConfig;
import com.github.sarxos.ha.runtime.WebSocketConfig;
import com.github.sarxos.ha.ws.DeviceWebSocket;
import com.github.sarxos.ha.ws.DeviceWebSocketCheck;

import io.quarkus.arc.deployment.ExcludedTypeBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem.ValidationErrorBuildItem;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.LaunchModeBuildItem;
import io.quarkus.runtime.LaunchMode;


/**
 * Decides at build time about the WebSocket endpoint {@link DeviceWebSocket} - whether the
 * application has it, and whether it should be secured. The endpoint controls devices, so a
 * production build has it only on request ({@link IsWebSocketEnabled}), and then with a login by
 * default ({@link DeviceWebSocketCheck}).
 *
 * @author Bartosz Firyn (sarxos)
 */
class WebSocketProcessor {

	/**
	 * Removes the endpoint and its check from a build that does not need them, a production build
	 * without a page or any build with {@code ha.ws.enabled=false}. The endpoint is not a bean
	 * then, so WebSockets Next does not open it, and its path returns 404.
	 *
	 * @return Types excluded from the beans
	 */
	@BuildStep(onlyIfNot = IsWebSocketEnabled.class)
	List<ExcludedTypeBuildItem> doExcludeDeviceWebSocket() {

		final var deviceWsType = new ExcludedTypeBuildItem(DeviceWebSocket.class.getName());
		final var deviceWsCheckType = new ExcludedTypeBuildItem(DeviceWebSocketCheck.class.getName());

		return List.of(deviceWsType, deviceWsCheckType);
	}

	/**
	 * Stops a build that asks for the service panel in production but disables the WebSocket
	 * endpoint, which the panel needs. Without this check the panel would silently not be there.
	 *
	 * @param phase the validation phase of ArC, only to run this step in it
	 * @param panelConfig the configuration of the service panel
	 * @param wsConfig the build settings of the endpoint
	 * @return The error, {@code null} when the settings agree
	 */
	@BuildStep
	ValidationErrorBuildItem doValidatePanelHasWebSocket(
		final ValidationPhaseBuildItem phase,
		final PanelConfig panelConfig,
		final WebSocketConfig wsConfig) {

		final var isPanelRequested = panelConfig.alwaysInclude();

		if (!isPanelRequested) {
			return null;
		}

		final var isWsDisabled = wsConfig
			.enabled()
			.filter(BooleanUtils::isFalse)
			.isPresent();

		if (!isWsDisabled) {
			return null;
		}

		final var error = new PanelWithoutWebSocketException();

		return new ValidationErrorBuildItem(error);
	}

	/**
	 * Stops a production build with the endpoint that needs a login but has no login extension.
	 * Without it every browser would get 401 only at runtime. Every login extension, for example
	 * {@code quarkus-elytron-security-properties-file}, {@code quarkus-oidc} or
	 * {@code quarkus-smallrye-jwt}, brings Quarkus Security, so the build looks for its capability.
	 *
	 * @param phase the validation phase of ArC, only to run this step in it
	 * @param capabilities the capabilities of the extensions of the application
	 * @param mode the mode of this build
	 * @param wsConfig the build settings of the endpoint
	 * @return The error, {@code null} when the endpoint is secure or open on purpose
	 */
	@BuildStep(onlyIf = IsWebSocketEnabled.class)
	ValidationErrorBuildItem doValidateRequiredWebSocketAuth(
		final ValidationPhaseBuildItem phase,
		final Capabilities capabilities,
		final LaunchModeBuildItem mode,
		final WebSocketConfig wsConfig) {

		final var launch = mode.getLaunchMode();
		final var isProductionLaunch = launch == LaunchMode.NORMAL;
		final var isAnonymousWsConnectionAllowed = wsConfig.allowAnonymous();

		if (!isProductionLaunch || isAnonymousWsConnectionAllowed) {
			return null;
		}

		final var hasQuarkusSecurity = capabilities.isPresent(Capability.SECURITY);

		if (hasQuarkusSecurity) {
			return null;
		}

		final var error = new UnsecuredWebSocketException();

		return new ValidationErrorBuildItem(error);
	}
}
