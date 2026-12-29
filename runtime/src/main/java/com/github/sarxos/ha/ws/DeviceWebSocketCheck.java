package com.github.sarxos.ha.ws;

import static io.quarkus.websockets.next.HttpUpgradeCheck.CheckResult.permitUpgrade;
import static io.quarkus.websockets.next.HttpUpgradeCheck.CheckResult.permitUpgradeSync;
import static io.quarkus.websockets.next.HttpUpgradeCheck.CheckResult.rejectUpgrade;
import static io.quarkus.websockets.next.HttpUpgradeCheck.CheckResult.rejectUpgradeSync;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.github.sarxos.ha.runtime.IotDeviceConfig;

import io.quarkus.logging.Log;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.vertx.http.runtime.VertxHttpBuildTimeConfig;
import io.quarkus.websockets.next.HttpUpgradeCheck;
import io.smallrye.mutiny.Uni;
import io.vertx.core.http.HttpHeaders;
import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Guards the handshake of {@link DeviceWebSocket}. It checks the {@code Origin} of a browser page in
 * every mode ({@link OriginRule}), and in production it also needs a user who logged in, unless
 * {@code quarkus.iot-device.ws.allow-anonymous} is true. Without a login it also checks the host
 * name of a browser page ({@link AnonymousAccess}), so a page of a public domain cannot take over
 * the own host with DNS rebinding.
 * <p>
 * The login itself is done by the login extension of the application, for example Basic with
 * {@code quarkus-elytron-security-properties-file}. This check only reads its result, and asks the
 * browser for the Basic login when the handshake came without it ({@link LoginChallenge}).
 * <p>
 * The build removes this check together with the endpoint, when the application does not need the
 * endpoint. It also stops a production build that needs a login but has no login extension.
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
	 * Checks whether a login is needed, and checks the host name without one.
	 */
	@Inject
	AnonymousAccess anonymousAccess;

	/**
	 * Headers that ask a browser for its login.
	 */
	@Inject
	LoginChallenge loginChallenge;

	/**
	 * Runtime settings - allowed origins and roles ({@code quarkus.iot-device.access}).
	 */
	@Inject
	IotDeviceConfig config;

	/**
	 * Settings of the HTTP server. The warning about a missing login takes the HTTP root path from
	 * here.
	 */
	@Inject
	VertxHttpBuildTimeConfig httpConfig;

	/**
	 * Rule for the {@code Origin} header, made once from the configuration.
	 */
	private OriginRule origins;

	/**
	 * Roles of which a user needs one, empty when any user who logged in is allowed.
	 */
	private List<String> roles;

	/**
	 * True from a handshake that was asked for a login until a handshake with a login. When another
	 * handshake without a login comes in this time, the browser has no login to send.
	 */
	private final AtomicBoolean loginAsked = new AtomicBoolean();

	/**
	 * True after the first warning about a handshake without a login. Later refusals go to the
	 * debug log, so a foreign page cannot fill the log.
	 */
	private final AtomicBoolean loginWarned = new AtomicBoolean();

	/**
	 * Makes the rules from the configuration.
	 */
	@PostConstruct
	void init() {

		final var access = config.access();
		final var allowedOrigins = access.allowedOrigins();

		origins = OriginRule.of(allowedOrigins);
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
		final var host = AnonymousAccess.hostOf(request);

		if (!origins.allows(origin, host)) {
			Log.debugf("WebSocket handshake from origin %s rejected, host is %s", origin, host);
			return rejectUpgrade(FORBIDDEN);
		}

		if (anonymousAccess.isLoginRequired()) {
			return context
				.securityIdentity()
				.map(this::authorize);
		}

		// A client without an Origin header is not a browser, so DNS rebinding does not apply to it.

		if (origin == null || anonymousAccess.isHostAllowed(request)) {
			return permitUpgrade();
		}

		return rejectUpgrade(FORBIDDEN);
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
			return askForLogin();
		}

		loginAsked.set(false);

		final var allowed = roles.isEmpty() || roles
			.stream()
			.anyMatch(identity::hasRole);

		if (!allowed) {

			final var user = identity
				.getPrincipal()
				.getName();

			Log.debugf("WebSocket handshake of %s rejected, no role of %s", user, roles);

			return rejectUpgradeSync(FORBIDDEN);
		}

		return permitUpgradeSync();
	}

	/**
	 * Rejects a handshake without a login, and asks the browser for the login when it can send one.
	 * <p>
	 * The first handshake of the service panel always comes without the Basic login, and the browser
	 * repeats it with the login at once. This is normal, so it goes only to the debug log. The
	 * warning comes when the login does not follow.
	 *
	 * @return Rejected with 401
	 */
	private CheckResult askForLogin() {

		final var headers = loginChallenge.headers();

		// Without a Basic login there is nothing to ask for. A browser would have sent the cookie of
		// a form login or OIDC already, so this user has not logged in.

		if (headers.isEmpty()) {
			warnNoLogin();
			return rejectUpgradeSync(UNAUTHORIZED);
		}

		// The answer 401 with the headers asks the browser to repeat the handshake with its login. The
		// flag remembers that we asked, and a handshake with a login clears it. The compareAndSet()
		// checks and sets the flag in one step, because handshakes come on many threads. It returns
		// true when we ask for the first time, and then the login can still come, so a warning would
		// be false. It returns false when we asked before and no login came, so the page probably
		// does not need a login and the browser has nothing to send. Then the warning says how to
		// fix it.

		if (loginAsked.compareAndSet(false, true)) {
			Log.debugf("WebSocket handshake without a login rejected, the browser was asked for the login");
		} else {
			warnNoLogin();
		}

		return rejectUpgradeSync(UNAUTHORIZED, headers);
	}

	/**
	 * Logs a handshake without a login. The first one is a warning, because the usual cause is a
	 * page of the application without a login. The browser then has no credentials to send with
	 * the handshake. Later ones go to the debug log.
	 * <p>
	 * The warning gives an example of a permission that protects the page. Its path must contain the
	 * HTTP root path, for example {@code /app/}, because Quarkus does not add the root path to a
	 * permission path that starts with a slash. The configured root path always has a slash at the
	 * start and at the end.
	 */
	private void warnNoLogin() {

		if (loginWarned.compareAndSet(false, true)) {

			final var rootPath = httpConfig.rootPath();

			Log.warnf("""
				WebSocket handshake without a login rejected. The endpoint /ws/device needs a \
				login in production, and a browser sends it only after a page of the same host \
				asked for it. Protect the page that opens the endpoint, for example with \
				quarkus.http.auth.permission.<name>.paths=%s and \
				quarkus.http.auth.permission.<name>.policy=authenticated.""", rootPath);
		} else {
			Log.debug("WebSocket handshake without a login rejected");
		}
	}
}
