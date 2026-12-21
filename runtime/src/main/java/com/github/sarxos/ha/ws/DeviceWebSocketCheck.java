package com.github.sarxos.ha.ws;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.github.sarxos.ha.runtime.HaConfig;
import com.github.sarxos.ha.runtime.WebSocketConfig;

import io.quarkus.logging.Log;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.websockets.next.HttpUpgradeCheck;
import io.smallrye.mutiny.Uni;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Guards the handshake of {@link DeviceWebSocket}. It checks the {@code Origin} of a browser page in
 * every mode ({@link OriginRule}), and in production it also needs a user who logged in, unless
 * {@code ha.ws.allow-anonymous} is true. Without a login it also checks the host name of a browser
 * page ({@link HostRule}), so a page of a public domain cannot take over the own host with DNS
 * rebinding.
 * <p>
 * The host comes from the authority of the request, which is the {@code Host} header, or the
 * forwarded host when the proxy support of Quarkus is on
 * ({@code quarkus.http.proxy.enable-forwarded-host}). The login itself is done by the login extension of the
 * application, for example Basic with {@code quarkus-elytron-security-properties-file}. This check
 * only reads its result.
 * <p>
 * The build removes this check together with the endpoint, when the application does not need the
 * endpoint. It also stops a production build that needs a login but has no login extension.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class DeviceWebSocketCheck implements HttpUpgradeCheck {

	/**
	 * HTTP status for a handshake without a user who logged in.
	 */
	private static final int UNAUTHORIZED = 401;

	/**
	 * HTTP status for a handshake from a page of another origin, or of a user without an allowed
	 * role.
	 */
	private static final int FORBIDDEN = 403;

	/**
	 * Build settings of the endpoint - whether anonymous users are allowed.
	 */
	@Inject
	WebSocketConfig wsConfig;

	/**
	 * Runtime settings - allowed origins, host names and roles ({@code ha.access}).
	 */
	@Inject
	HaConfig config;

	/**
	 * Rule for the {@code Origin} header, made once from the configuration.
	 */
	private OriginRule origins;

	/**
	 * Rule for the {@code Host} header of a handshake without a login, made once from the
	 * configuration.
	 */
	private HostRule hosts;

	/**
	 * Roles of which a user needs one, empty when any user who logged in is allowed.
	 */
	private List<String> roles;

	/**
	 * True after the first warning about a refused host name. Later refusals go to the debug log,
	 * so a foreign page cannot fill the log.
	 */
	private final AtomicBoolean hostWarned = new AtomicBoolean();

	/**
	 * True after the first warning about a handshake without a login. Later refusals go to the
	 * debug log.
	 */
	private final AtomicBoolean loginWarned = new AtomicBoolean();

	/**
	 * Makes the rules from the configuration.
	 */
	@PostConstruct
	void init() {

		final var access = config.access();
		final var allowedOrigins = access.allowedOrigins();
		final var allowedHosts = access.allowedHosts();

		origins = OriginRule.of(allowedOrigins);
		hosts = HostRule.of(allowedHosts);
		roles = access
			.rolesAllowed()
			.orElse(List.of());
	}

	/**
	 * Applies this check only to the device endpoint, not to WebSocket endpoints of the
	 * application.
	 *
	 * @param endpointId the identifier of the endpoint
	 * @return True for {@link DeviceWebSocket}
	 */
	@Override
	public boolean appliesTo(final String endpointId) {
		return DeviceWebSocket.ENDPOINT_ID.equals(endpointId);
	}

	/**
	 * Checks the origin of the handshake, and in production the user. Without a login it checks the
	 * host name of a browser page instead of the user.
	 *
	 * @param context the handshake
	 * @return Permitted, or rejected with 403 for another origin or a public host name without a
	 *         login, 401 without a login and 403 without an allowed role
	 */
	@Override
	public Uni<CheckResult> perform(final HttpUpgradeContext context) {

		final var request = context.httpRequest();
		final var origin = request.getHeader(HttpHeaders.ORIGIN);
		final var host = hostOf(request);

		if (!origins.allows(origin, host)) {
			Log.debugf("WebSocket handshake from origin %s rejected, host is %s", origin, host);
			return CheckResult.rejectUpgrade(FORBIDDEN);
		}

		if (isLoginRequired()) {
			return context
				.securityIdentity()
				.map(this::authorize);
		}

		if (origin == null) {
			return CheckResult.permitUpgrade();
		}

		return checkHost(host);
	}

	/**
	 * Returns the host and port of the request, for example {@code barrel.local:8080}. Quarkus
	 * puts the forwarded host of a proxy into the authority, when its proxy support is on, and
	 * HTTP/2 has the authority without a {@code Host} header.
	 *
	 * @param request the handshake request
	 * @return Host and port, null when the request has no authority
	 */
	private static String hostOf(final HttpServerRequest request) {

		final var authority = request.authority();

		if (authority == null) {
			return null;
		}

		return authority.toString();
	}

	/**
	 * Checks the host name of a browser page that opens the endpoint without a login. A client
	 * without an {@code Origin} header is not a browser, so DNS rebinding does not apply to it and
	 * this check is not needed for it.
	 *
	 * @param host the host and port of the request
	 * @return Permitted for a private or configured host name, rejected with 403 otherwise
	 */
	private Uni<CheckResult> checkHost(final String host) {

		if (hosts.allows(host)) {
			return CheckResult.permitUpgrade();
		}

		if (hostWarned.compareAndSet(false, true)) {
			Log.warnf("""
				WebSocket handshake for host %s rejected. Without a login the endpoint /ws/device \
				allows only IP addresses and private host names, because a page of a public domain \
				could point that domain to this application (DNS rebinding). Add the host name to \
				ha.access.allowed-hosts, or require a login.""", host);
		} else {
			Log.debugf("WebSocket handshake for host %s rejected", host);
		}

		return CheckResult.rejectUpgrade(FORBIDDEN);
	}

	/**
	 * Tells whether the handshake needs a user who logged in. Only production does, unless the
	 * configuration allows anonymous users.
	 *
	 * @return True in production without {@code ha.ws.allow-anonymous}
	 */
	private boolean isLoginRequired() {

		final var mode = LaunchMode.current();
		final var isProductionLaunch = mode == LaunchMode.NORMAL;

		if (!isProductionLaunch) {
			return false;
		}

		final var isAnonymousWsConnectionAllowed = wsConfig.allowAnonymous();

		return !isAnonymousWsConnectionAllowed;
	}

	/**
	 * Checks the user of the handshake.
	 *
	 * @param identity the user, anonymous when nobody logged in
	 * @return Permitted for a user with an allowed role, rejected otherwise
	 */
	private CheckResult authorize(final SecurityIdentity identity) {

		final var anonymous = identity == null || identity.isAnonymous();

		if (anonymous) {
			warnNoLogin();
			return CheckResult.rejectUpgradeSync(UNAUTHORIZED);
		}

		final var allowed = roles.isEmpty() || roles
			.stream()
			.anyMatch(identity::hasRole);

		if (!allowed) {

			final var user = identity
				.getPrincipal()
				.getName();

			Log.debugf("WebSocket handshake of %s rejected, no role of %s", user, roles);

			return CheckResult.rejectUpgradeSync(FORBIDDEN);
		}

		return CheckResult.permitUpgradeSync();
	}

	/**
	 * Logs a handshake without a login. The first one is a warning, because the usual cause is a
	 * page of the application without a login. The browser then has no credentials to send with
	 * the handshake. Later ones go to the debug log.
	 */
	private void warnNoLogin() {

		if (loginWarned.compareAndSet(false, true)) {
			Log.warn("""
				WebSocket handshake without a login rejected. The endpoint /ws/device needs a \
				login in production, and a browser sends it only after a page of the same host \
				asked for it. Protect the page that opens the endpoint, for example with \
				quarkus.http.auth.permission.<name>.paths=/ and \
				quarkus.http.auth.permission.<name>.policy=authenticated.""");
		} else {
			Log.debug("WebSocket handshake without a login rejected");
		}
	}
}
