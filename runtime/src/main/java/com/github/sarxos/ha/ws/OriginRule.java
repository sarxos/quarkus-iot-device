package com.github.sarxos.ha.ws;

import static java.util.stream.Collectors.toUnmodifiableSet;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;


/**
 * Tells whether a browser page may open the WebSocket endpoint, from the {@code Origin} header of
 * the handshake. Browsers do not apply the same-origin policy to a WebSocket handshake, so without
 * this rule any page open in a browser of the home network could send commands to devices.
 * <p>
 * A page from the same host as the application is allowed. The host comes from the {@code Host}
 * header, and the scheme is not compared, so a proxy that ends TLS in front of the application
 * does not block its own pages. Other origins are allowed only when they are in the configuration.
 * A handshake without an {@code Origin} header is allowed, because it does not come from a
 * browser page. A client outside a browser can send any origin, so this rule does not replace a
 * login.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class OriginRule {

	/**
	 * Port of a URI without an explicit port.
	 */
	private static final int NO_PORT = -1;

	/**
	 * Default port of {@code https} and {@code wss}.
	 */
	private static final int SECURE_PORT = 443;

	/**
	 * Default port of {@code http} and {@code ws}.
	 */
	private static final int PLAIN_PORT = 80;

	/**
	 * Allowed origins of other pages, in normal form.
	 */
	private final Set<String> allowed;

	/**
	 * Creates the rule.
	 *
	 * @param allowed allowed origins of other pages, in normal form
	 */
	private OriginRule(final Set<String> allowed) {
		this.allowed = allowed;
	}

	/**
	 * Creates the rule from the configured origins.
	 *
	 * @param origins the allowed origins of other pages, for example {@code https://ha.example.com}
	 * @return The rule
	 */
	static OriginRule of(final Optional<List<String>> origins) {

		final var allowed = origins
			.orElse(List.of())
			.stream()
			.map(OriginRule::normalize)
			.flatMap(Optional::stream)
			.collect(toUnmodifiableSet());

		return new OriginRule(allowed);
	}

	/**
	 * Tells whether a handshake may open the endpoint.
	 *
	 * @param origin the {@code Origin} header, null when the client is not a browser page
	 * @param host the {@code Host} header, for example {@code beczkochron.local:8080}
	 * @return True when the handshake has no origin, comes from the own host or from an allowed
	 *         origin
	 */
	boolean allows(final String origin, final String host) {

		if (origin == null) {
			return true;
		}

		final var normalized = normalize(origin);

		if (normalized.isEmpty()) {
			return false;
		}

		final var page = normalized.get();

		if (allowed.contains(page)) {
			return true;
		}

		return isOwnHost(page, host);
	}

	/**
	 * Tells whether an origin is the host of the application. The origin takes the scheme of the
	 * page, so the default port of the page applies to a {@code Host} header without a port.
	 *
	 * @param page the origin of the page, in normal form
	 * @param host the {@code Host} header
	 * @return True when the origin has the host and port of the {@code Host} header
	 */
	private static boolean isOwnHost(final String page, final String host) {

		if (isBlank(host)) {
			return false;
		}

		final var scheme = URI
			.create(page)
			.getScheme();

		final var own = normalize(scheme + "://" + host);

		return own
			.filter(page::equals)
			.isPresent();
	}

	/**
	 * Brings an origin to one form: scheme and host in lower case and an explicit port, for
	 * example {@code https://ha.example.com:443}.
	 *
	 * @param origin the origin, for example {@code https://HA.example.com}
	 * @return Origin in normal form, empty when it is not a valid origin, for example
	 *         {@code null} from a sandboxed page
	 */
	static Optional<String> normalize(final String origin) {

		final URI uri;

		try {
			uri = new URI(origin.strip());
		} catch (final URISyntaxException e) {
			return Optional.empty();
		}

		final var scheme = uri.getScheme();
		final var host = uri.getHost();

		if (scheme == null || host == null) {
			return Optional.empty();
		}

		final var lowerScheme = scheme.toLowerCase(Locale.ROOT);
		final var lowerHost = host.toLowerCase(Locale.ROOT);
		final var port = portOf(uri, lowerScheme);
		final var normal = "%s://%s:%s".formatted(lowerScheme, lowerHost, port);

		return Optional.of(normal);
	}

	/**
	 * Returns the port of an origin, or the default port of its scheme.
	 *
	 * @param uri the origin
	 * @param scheme the scheme in lower case
	 * @return The port
	 */
	private static int portOf(final URI uri, final String scheme) {

		final var port = uri.getPort();

		if (port != NO_PORT) {
			return port;
		}

		final var secure = "https".equals(scheme) || "wss".equals(scheme);

		return secure ? SECURE_PORT : PLAIN_PORT;
	}
}
