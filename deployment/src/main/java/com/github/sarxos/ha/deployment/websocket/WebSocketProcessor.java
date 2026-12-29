package com.github.sarxos.ha.deployment.websocket;

import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.toSet;

import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.BooleanUtils;
import org.jboss.jandex.DotName;
import org.jboss.logging.Logger;

import com.github.sarxos.ha.deployment.errors.PanelWithoutWebSocketException;
import com.github.sarxos.ha.deployment.errors.UnsecuredWebSocketException;
import com.github.sarxos.ha.runtime.PanelConfig;
import com.github.sarxos.ha.runtime.WebSocketConfig;
import com.github.sarxos.ha.ws.DeviceWebSocket;
import com.github.sarxos.ha.ws.DeviceWebSocketCheck;

import io.quarkus.arc.deployment.ExcludedTypeBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem.ValidationErrorBuildItem;
import io.quarkus.arc.processor.BeanInfo;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.Produce;
import io.quarkus.deployment.builditem.LaunchModeBuildItem;
import io.quarkus.deployment.builditem.ServiceStartBuildItem;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.quarkus.websockets.next.deployment.config.WebSocketsServerBuildConfig;


/**
 * Decides at build time about the WebSocket endpoint {@link DeviceWebSocket} - whether the
 * application has it, and whether it should be secured. The endpoint controls devices, so a
 * production build has it only on request ({@link IsWebSocketEnabled}), and then with a login by
 * default ({@link DeviceWebSocketCheck}).
 */
class WebSocketProcessor {

	/**
	 * Interface of the beans that read a login from a request, one bean for each kind of login.
	 */
	private static final DotName AUTH_MECHANISM = DotName.createSimple(HttpAuthenticationMechanism.class);

	/**
	 * Authentication mechanism of {@code quarkus-smallrye-jwt}, which reads a bearer token. A name,
	 * not a class literal, because the extension does not depend on {@code quarkus-smallrye-jwt}.
	 */
	private static final DotName JWT_AUTH_MECHANISM = DotName
		.createSimple("io.quarkus.smallrye.jwt.runtime.auth.JWTAuthMechanism");

	/**
	 * Warning for a build where a bearer token is the only login.
	 */
	private static final String BEARER_TOKEN_ONLY = """
		The only login of the application is a bearer token (quarkus-smallrye-jwt). A browser does \
		not send it when it opens the WebSocket endpoint /ws/device, so pages, for example the \
		devices service panel, will get 401. Add a login that a browser sends by itself, for \
		example quarkus-elytron-security-properties-file with quarkus.http.auth.basic=true, or \
		quarkus-oidc with quarkus.oidc.application-type=web-app. Ignore this warning when only \
		scripts use the endpoint, or when the token is in a cookie.""";

	/**
	 * Logger of the build. The Quarkus {@code Log} class works only in application code, which
	 * Quarkus changes at build time, so the build uses JBoss Logging directly.
	 */
	private static final Logger LOG = Logger.getLogger(WebSocketProcessor.class);

	/**
	 * Removes the endpoint and its check from a build that does not need them, a production build
	 * without a page or any build with {@code quarkus.iot-device.ws.enabled=false}. The endpoint is
	 * not a bean then, so WebSockets Next does not open it, and its path returns 404.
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
	 * Without it every browser would get 401 only at runtime. Every login extension brings Quarkus
	 * Security, so the build looks for its capability.
	 * <p>
	 * A page can use only a login that the browser sends by itself with the handshake:
	 * <ul>
	 * <li>Basic, for example {@code quarkus-elytron-security-properties-file} with
	 * {@code quarkus.http.auth.basic=true}.</li>
	 * <li>A form login, which keeps the user in a cookie.</li>
	 * <li>{@code quarkus-oidc} with {@code quarkus.oidc.application-type=web-app}, which keeps the
	 * user in a cookie too. The default type {@code service} accepts only a bearer token.</li>
	 * </ul>
	 * A bearer token, for example from {@code quarkus-smallrye-jwt}, is for scripts and other
	 * clients outside a browser. The JavaScript {@code WebSocket} API cannot set the
	 * {@code Authorization} header, so the service panel would always get 401.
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

	/**
	 * Logs a warning when a production build has the endpoint, but a bearer token is the only login.
	 * The build passes, because scripts can use the endpoint with a token, but a browser gets 401.
	 * <p>
	 * WebSockets Next has a way to send the token from a page. JavaScript puts it into the name of a
	 * subprotocol, and with {@code quarkus.websockets-next.server.propagate-subprotocol-headers=true}
	 * Quarkus copies it to the {@code Authorization} header. An application with this setting gets no
	 * warning, unless it has the service panel. The panel does not send the token this way, and a
	 * browser could not open the page of the panel with a token anyway.
	 *
	 * @param phase the validation phase of ArC, which knows all beans of the application
	 * @param mode the mode of this build
	 * @param wsConfig the build settings of the endpoint
	 * @param panelConfig the configuration of the service panel
	 * @param wsServerConfig the build settings of WebSockets Next
	 */
	@BuildStep(onlyIf = IsWebSocketEnabled.class)
	@Produce(ServiceStartBuildItem.class)
	void doValidateBrowserCanLogIn(
		final ValidationPhaseBuildItem phase,
		final LaunchModeBuildItem mode,
		final WebSocketConfig wsConfig,
		final PanelConfig panelConfig,
		final WebSocketsServerBuildConfig wsServerConfig) {

		final var launch = mode.getLaunchMode();
		final var isProductionLaunch = launch == LaunchMode.NORMAL;
		final var isAnonymousWsConnectionAllowed = wsConfig.allowAnonymous();

		if (!isProductionLaunch || isAnonymousWsConnectionAllowed) {
			return;
		}

		final var isPanelRequested = panelConfig.alwaysInclude();
		final var isTokenInSubprotocolAllowed = wsServerConfig.propagateSubprotocolHeaders();

		// A page of the application can send the token as a subprotocol, but the panel cannot.

		if (isTokenInSubprotocolAllowed && !isPanelRequested) {
			return;
		}

		final var mechanisms = findAuthMechanisms(phase);
		final var isBearerTokenOnlyLogin = Set
			.of(JWT_AUTH_MECHANISM)
			.equals(mechanisms);

		if (isBearerTokenOnlyLogin) {
			LOG.warn(BEARER_TOKEN_ONLY);
		}
	}

	/**
	 * Finds classes of the authentication mechanisms that the application uses. Quarkus adds Basic
	 * as a default bean, which gives way to any other mechanism, so default beans are left out.
	 *
	 * @param phase the validation phase of ArC, which knows all beans of the application
	 * @return Names of the classes, empty when the application has no mechanism of its own
	 */
	private static Set<DotName> findAuthMechanisms(final ValidationPhaseBuildItem phase) {
		return phase
			.getContext()
			.beans()
			.filter(bean -> bean.hasType(AUTH_MECHANISM))
			.filter(not(BeanInfo::isDefaultBean))
			.stream()
			.map(BeanInfo::getBeanClass)
			.collect(toSet());
	}
}
