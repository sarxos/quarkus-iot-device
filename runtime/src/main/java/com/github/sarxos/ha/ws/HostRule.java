package com.github.sarxos.ha.ws;

import static java.util.stream.Collectors.toUnmodifiableSet;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.Strings.CS;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;


/**
 * Tells whether a handshake without a login names a host that a foreign page cannot take over.
 * <p>
 * The {@link OriginRule} compares the {@code Origin} of a page with the {@code Host} header. A
 * page of a public domain can still pass it with DNS rebinding. The domain first gives the address
 * of the attacker and later the address of the application, so the browser sends both headers
 * with the foreign name. Public DNS cannot give an IP address, {@code localhost}, a name without a
 * dot or a name in a private suffix, for example {@code barrel.local}, so these names are safe.
 * Other names must be in the configuration. With a login the rule is not needed, because the
 * browser does not send the credentials of the application to a foreign name.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class HostRule {

	/**
	 * Suffixes of names that public DNS does not give.
	 */
	private static final List<String> PRIVATE_SUFFIXES = List.of(
		".localhost",
		".local",
		".lan",
		".home",
		".home.arpa",
		".internal");

	/**
	 * Name of the own machine.
	 */
	private static final String LOCALHOST = "localhost";

	/**
	 * Form of an IPv4 address.
	 */
	private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

	/**
	 * Separator of the labels of a host name.
	 */
	private static final String DOT = ".";

	/**
	 * Separator of the groups of an IPv6 address.
	 */
	private static final String COLON = ":";

	/**
	 * Additional allowed host names in lower case.
	 */
	private final Set<String> allowed;

	/**
	 * Creates the rule.
	 *
	 * @param allowed additional allowed host names in lower case
	 */
	private HostRule(final Set<String> allowed) {
		this.allowed = allowed;
	}

	/**
	 * Creates the rule from the configured host names.
	 *
	 * @param hosts additional allowed host names, for example {@code barrel.example.com}
	 * @return The rule
	 */
	static HostRule of(final Optional<List<String>> hosts) {

		final var allowed = hosts
			.orElse(List.of())
			.stream()
			.map(HostRule::lowerCase)
			.map(HostRule::withoutBrackets)
			.collect(toUnmodifiableSet());

		return new HostRule(allowed);
	}

	/**
	 * Tells whether a handshake without a login may open the endpoint under this host.
	 *
	 * @param header the {@code Host} header, for example {@code barrel.local:8080}
	 * @return True for an IP address, a private name or a configured name
	 */
	boolean allows(final String header) {

		final var host = hostOf(header);

		if (host.isEmpty()) {
			return false;
		}

		final var name = host.get();

		return isAddress(name) || isPrivate(name) || allowed.contains(name);
	}

	/**
	 * Takes the host name from a {@code Host} header, without the port and without the brackets
	 * of an IPv6 address.
	 *
	 * @param header the header, for example {@code [::1]:8080}
	 * @return Host in lower case, empty when the header is missing or invalid
	 */
	private static Optional<String> hostOf(final String header) {

		if (isBlank(header)) {
			return Optional.empty();
		}

		final URI uri;

		try {
			uri = new URI("http://" + header.strip());
		} catch (final URISyntaxException e) {
			return Optional.empty();
		}

		return Optional
			.ofNullable(uri.getHost())
			.map(HostRule::lowerCase)
			.map(HostRule::withoutBrackets);
	}

	/**
	 * Tells whether a host is an IP address. DNS rebinding needs a name, so an address is safe.
	 *
	 * @param host the host without brackets
	 * @return True for an IPv4 or IPv6 address
	 */
	private static boolean isAddress(final String host) {

		final var ipv4 = IPV4
			.matcher(host)
			.matches();

		return ipv4 || host.contains(COLON);
	}

	/**
	 * Tells whether public DNS cannot give a host name.
	 *
	 * @param host the host name in lower case
	 * @return True for {@code localhost}, a name without a dot or a name in a private suffix
	 */
	private static boolean isPrivate(final String host) {

		if (LOCALHOST.equals(host) || !host.contains(DOT)) {
			return true;
		}

		return PRIVATE_SUFFIXES
			.stream()
			.anyMatch(host::endsWith);
	}

	/**
	 * Brings a host name to lower case.
	 *
	 * @param host the host name
	 * @return Host name in lower case
	 */
	private static String lowerCase(final String host) {
		return host.toLowerCase(Locale.ROOT);
	}

	/**
	 * Removes the brackets of an IPv6 address.
	 *
	 * @param host the host, for example {@code [::1]}
	 * @return Host without brackets, for example {@code ::1}
	 */
	private static String withoutBrackets(final String host) {

		final var opened = CS.removeStart(host, "[");

		return CS.removeEnd(opened, "]");
	}
}
