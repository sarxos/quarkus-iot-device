package com.github.sarxos.ha.runtime;

import static org.apache.commons.lang3.StringUtils.isEmpty;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;


/**
 * Checks {@link WebOrigin} with the URI parser of the JDK. The parser takes the value apart, and
 * this validator checks that only the parts of an origin are there.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class WebOriginValidator implements ConstraintValidator<WebOrigin, String> {

	/**
	 * Schemes of web pages.
	 */
	private static final Set<String> SCHEMES = Set.of("http", "https");

	/**
	 * Port of a URI without an explicit port.
	 */
	private static final int NO_PORT = -1;

	/**
	 * Highest TCP port.
	 */
	private static final int MAX_PORT = 65535;

	/**
	 * Checks one value.
	 *
	 * @param value the value, for example {@code https://ha.example.com}
	 * @param context the context of the validation
	 * @return True for a web origin or null, false otherwise
	 */
	@Override
	public boolean isValid(final String value, final ConstraintValidatorContext context) {

		if (value == null) {
			return true;
		}

		final URI uri;

		try {
			uri = new URI(value);
		} catch (final URISyntaxException e) {
			return false;
		}

		return isOrigin(uri);
	}

	/**
	 * Tells whether a URI has only the parts of an origin.
	 *
	 * @param uri the parsed value
	 * @return True for a scheme of a web page, a host, an optional valid port and nothing else
	 */
	private static boolean isOrigin(final URI uri) {

		final var scheme = uri.getScheme();

		if (scheme == null) {
			return false;
		}

		final var lowerScheme = scheme.toLowerCase(Locale.ROOT);

		if (!SCHEMES.contains(lowerScheme)) {
			return false;
		}

		final var host = uri.getHost();
		final var user = uri.getRawUserInfo();
		final var path = uri.getRawPath();
		final var query = uri.getRawQuery();
		final var fragment = uri.getRawFragment();

		if (host == null || user != null || !isEmpty(path) || query != null || fragment != null) {
			return false;
		}

		final var port = uri.getPort();

		return port == NO_PORT || port > 0 && port <= MAX_PORT;
	}
}
