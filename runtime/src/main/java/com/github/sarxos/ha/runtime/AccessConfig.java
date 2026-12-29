package com.github.sarxos.ha.runtime;

import java.util.List;
import java.util.Optional;

import jakarta.validation.constraints.Pattern;


/**
 * Who may open the WebSocket endpoint {@code /ws/device} and the service panel, a group of
 * {@link IotDeviceConfig} under {@code quarkus.iot-device.access}. These settings can change at
 * runtime, for example per deployment behind a proxy. Whether the application has the endpoint and
 * needs a login is decided by the build ({@link WebSocketConfig}, {@code quarkus.iot-device.ws}).
 * Validated at start.
 */
public interface AccessConfig {

	/**
	 * Form of one host name without a port - labels separated by dots, the last one with a letter.
	 * IP addresses are always allowed, so the list takes names only.
	 */
	String HOST = "([A-Za-z0-9-]+\\.)*[A-Za-z0-9-]*[A-Za-z][A-Za-z0-9-]*";

	/**
	 * Origins of other web pages that may open the endpoint, for example
	 * {@code https://ha.example.com}. A page from the same host as the application is always
	 * allowed, and so is a client without an {@code Origin} header, which is not a browser.
	 *
	 * @return Allowed origins, empty when only the own host is allowed
	 */
	Optional<List<@WebOrigin(
		message = """
			An allowed origin must be a scheme, a host and an optional port, but it is \
			'${validatedValue}'. Set quarkus.iot-device.access.allowed-origins to origins like \
			https://ha.example.com, without a path.""") String>> allowedOrigins();

	/**
	 * Host names under which the application is open without a login, besides the names that
	 * public DNS cannot give - IP addresses, {@code localhost}, names without a dot and names in
	 * {@code .local}, {@code .lan}, {@code .home}, {@code .home.arpa}, {@code .internal} and
	 * {@code .localhost}. Without a login, the endpoint and the AsyncAPI document refuse other
	 * names, because a page of a public domain could point that domain to the application (DNS
	 * rebinding). With a login the name is not checked.
	 *
	 * @return Additional host names, for example {@code barrel.example.com}
	 */
	Optional<List<@Pattern(
		regexp = HOST,
		message = """
			An allowed host must be a host name without a port, but it is \
			'${validatedValue}'. Set quarkus.iot-device.access.allowed-hosts to names like \
			barrel.example.com.""") String>> allowedHosts();

	/**
	 * Roles that a user needs to open the endpoint and the service panel in production. One of
	 * them is enough. Without it, any user who logged in may open them. Not used with
	 * {@code quarkus.iot-device.ws.allow-anonymous=true}.
	 *
	 * @return Allowed roles, empty when any user who logged in is allowed
	 */
	Optional<List<String>> rolesAllowed();
}
