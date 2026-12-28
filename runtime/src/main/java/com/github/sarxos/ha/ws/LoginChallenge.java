package com.github.sarxos.ha.ws;

import static io.netty.handler.codec.http.HttpHeaderNames.WWW_AUTHENTICATE;

import java.util.List;
import java.util.Map;

import io.quarkus.vertx.http.runtime.VertxHttpBuildTimeConfig;
import io.quarkus.vertx.http.runtime.VertxHttpConfig;
import io.quarkus.vertx.http.runtime.security.BasicAuthenticationMechanism;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;


/**
 * Asks a browser for its Basic login when the handshake of {@link DeviceWebSocket} came without it.
 * <p>
 * A browser sends the Basic login by itself only to addresses under the page that asked for it. The
 * service panel is at {@code /q/ha/} and the endpoint is at {@code /ws/device}, so the first
 * handshake of the panel has no login. When the answer 401 has the header {@code WWW-Authenticate}
 * with the realm of the page, the browser repeats the handshake with the login it already knows.
 * Without the header it gives up, and the panel never connects.
 * <p>
 * Other kinds of login need no such header. A form login and OIDC of the type {@code web-app}
 * keep the user in a cookie, and a browser sends the cookie with every handshake.
 * <p>
 * The bean is application scoped, so it is created at the first refused handshake. Quarkus creates
 * {@link DeviceWebSocketCheck} early in the start, when the login mechanisms are not ready yet, and
 * a singleton would be created together with it and stop the start.
 */
@ApplicationScoped
public class LoginChallenge {

	/**
	 * Login mechanisms of the application, the same beans that Quarkus uses to check a login.
	 */
	@Inject
	Instance<HttpAuthenticationMechanism> mechanisms;

	/**
	 * Build settings of the HTTP server - whether the application has a form login.
	 */
	@Inject
	VertxHttpBuildTimeConfig vertxHttpConfig;

	/**
	 * Runtime settings of the HTTP server - the realm of the login.
	 */
	@Inject
	VertxHttpConfig vertxHttpRuntimeConfig;

	/**
	 * Headers for the answer 401, made once from the configuration.
	 */
	private Map<String, List<String>> headers;

	/**
	 * Makes the headers from the configuration.
	 */
	@PostConstruct
	void init() {

		final var hasBasicLogin = mechanisms
			.stream()
			.anyMatch(BasicAuthenticationMechanism.class::isInstance);

		// With a form login people log in with the form, and Basic is only for scripts. Quarkus does
		// not ask for Basic then, because the browser would open its own login window over the form.

		final var hasFormLogin = vertxHttpConfig
			.auth()
			.form();

		if (!hasBasicLogin || hasFormLogin) {
			headers = Map.of();
			return;
		}

		final var name = WWW_AUTHENTICATE.toString();
		final var value = basicChallenge();

		headers = Map.of(name, List.of(value));
	}

	/**
	 * Returns headers for the answer 401 to a handshake without a login.
	 *
	 * @return Header {@code WWW-Authenticate}, empty when the application has no Basic login
	 */
	public Map<String, List<String>> headers() {
		return headers;
	}

	/**
	 * Makes the value of the header. The realm must be the same as in the answer of Quarkus for the
	 * page, because the browser keeps one login for each realm.
	 *
	 * @return Header value, for example {@code Basic realm="barrel"}
	 */
	private String basicChallenge() {
		return vertxHttpRuntimeConfig
			.auth()
			.realm()
			.map("Basic realm=\"%s\""::formatted)
			.orElse("Basic");
	}
}
