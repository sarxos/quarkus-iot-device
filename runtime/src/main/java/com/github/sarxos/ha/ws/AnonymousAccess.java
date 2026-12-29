package com.github.sarxos.ha.ws;

import java.util.concurrent.atomic.AtomicBoolean;

import com.github.sarxos.ha.runtime.IotDeviceConfig;
import com.github.sarxos.ha.runtime.WebSocketConfig;

import io.quarkus.logging.Log;
import io.quarkus.runtime.LaunchMode;
import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Rules of access without a login, the same for every path that shows or controls the devices - the
 * WebSocket endpoint and the AsyncAPI document. It tells whether a login is needed. When it is not,
 * it tells whether the host name of a request is safe ({@link HostRule}), so a page of a public
 * domain cannot take over the own host with DNS rebinding.
 * <p>
 * The host comes from the authority of the request, which is the {@code Host} header, or the
 * forwarded host when the proxy support of Quarkus is on
 * ({@code quarkus.http.proxy.enable-forwarded-host}).
 */
@Singleton
public class AnonymousAccess {

	/**
	 * Build settings of the endpoint - whether anonymous users are allowed.
	 */
	@Inject
	WebSocketConfig wsConfig;

	/**
	 * Runtime settings - allowed host names ({@code quarkus.iot-device.access.allowed-hosts}).
	 */
	@Inject
	IotDeviceConfig config;

	/**
	 * Rule for the host name of a request without a login, made once from the configuration.
	 */
	private HostRule hosts;

	/**
	 * True after the first warning about a refused host name. Later refusals go to the debug log,
	 * so a foreign page cannot fill the log.
	 */
	private final AtomicBoolean hostWarned = new AtomicBoolean();

	/**
	 * Makes the rule from the configuration.
	 */
	@PostConstruct
	void init() {

		final var allowedHosts = config
			.access()
			.allowedHosts();

		hosts = HostRule.of(allowedHosts);
	}

	/**
	 * Checks whether a request needs a user who logged in. Only production does, unless the
	 * configuration allows anonymous users.
	 *
	 * @return True in production without {@code quarkus.iot-device.ws.allow-anonymous}
	 */
	public boolean isLoginRequired() {

		final var mode = LaunchMode.current();
		final var isProductionLaunch = mode == LaunchMode.NORMAL;

		if (!isProductionLaunch) {
			return false;
		}

		final var isAnonymousWsConnectionAllowed = wsConfig.allowAnonymous();

		return !isAnonymousWsConnectionAllowed;
	}

	/**
	 * Checks whether a request without a login may use its host name. A refused name is logged.
	 *
	 * @param request the request, also a handshake
	 * @return True for an IP address, a private name or a configured name
	 */
	public boolean isHostAllowed(final HttpServerRequest request) {

		final var host = hostOf(request);

		if (hosts.allows(host)) {
			return true;
		}

		final var path = request.path();

		if (hostWarned.compareAndSet(false, true)) {
			Log.warnf("""
				Request for %s on host %s rejected. Without a login this path allows only IP \
				addresses and private host names, because a page of a public domain could point \
				that domain to this application (DNS rebinding). Add the host name to \
				quarkus.iot-device.access.allowed-hosts, or require a login.""", path, host);
		} else {
			Log.debugf("Request for %s on host %s rejected", path, host);
		}

		return false;
	}

	/**
	 * Returns the host and port of the request, for example {@code barrel.local:8080}. Quarkus
	 * puts the forwarded host of a proxy into the authority, when its proxy support is on, and
	 * HTTP/2 has the authority without a {@code Host} header.
	 *
	 * @param request the request
	 * @return Host and port, null when the request has no authority
	 */
	static String hostOf(final HttpServerRequest request) {

		final var authority = request.authority();

		if (authority == null) {
			return null;
		}

		return authority.toString();
	}
}
