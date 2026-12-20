package com.github.sarxos.ha.deployment.panel;

import static org.apache.commons.lang3.StringUtils.removeStart;

import java.util.Optional;

import com.github.sarxos.ha.ws.DeviceSocket;

import io.quarkus.vertx.http.deployment.NonApplicationRootPathBuildItem;


/**
 * Where the service panel lives. The panel is under the non-application root path, by default
 * {@code /q/ha/}, but static resources are served from the HTTP root path. So the panel has two
 * forms of its path, and its page needs the path of the WebSocket endpoint.
 * <p>
 * Example for {@code quarkus.http.root-path=/app}: the browser opens {@code /app/q/ha/}, the
 * static resource endpoint is {@code /q/ha}, and the socket is {@code /app/ws/device}.
 *
 * @author Bartosz Firyn (sarxos)
 * @param absolutePath path of the panel from the server root, for example {@code /app/q/ha}
 * @param endpoint path of the panel from the HTTP root path, for example {@code /q/ha}
 * @param socketPath path of the WebSocket endpoint from the server root, for example
 *            {@code /app/ws/device}
 */
record PanelLocation(
	String absolutePath,
	String endpoint,
	String socketPath) {

	/**
	 * Path of the panel under the non-application root path.
	 */
	static final String PANEL_PATH = "ha";

	/**
	 * Finds where the panel lives. The panel needs the non-application root path inside the HTTP
	 * root path, because static resources are served only there. This is false for an absolute
	 * non-application root path outside the HTTP root path, for example
	 * {@code quarkus.http.root-path=/app} and {@code quarkus.http.non-application-root-path=/q}.
	 *
	 * @param root the non-application root path
	 * @return Location of the panel, empty when the panel cannot be served
	 */
	static Optional<PanelLocation> of(final NonApplicationRootPathBuildItem root) {

		final var attached = root.isAttachedToMainRouter();

		if (!attached) {
			return Optional.empty();
		}

		final var absolutePath = absolutePath(root);
		final var httpRoot = root.getNormalizedHttpRootPath();
		final var endpoint = "/" + removeStart(absolutePath, httpRoot);
		final var socketPath = httpRoot + removeStart(DeviceSocket.PATH, "/");
		final var location = new PanelLocation(absolutePath, endpoint, socketPath);

		return Optional.of(location);
	}

	/**
	 * Returns the path of the panel from the server root, also when the panel cannot be served.
	 * Warnings use it.
	 *
	 * @param root the non-application root path
	 * @return Path of the panel, for example {@code /q/ha}
	 */
	static String absolutePath(final NonApplicationRootPathBuildItem root) {
		return root.resolvePath(PANEL_PATH);
	}

	/**
	 * Returns the static resource endpoint of one panel file.
	 *
	 * @param file the file name, for example {@code panel.js}
	 * @return Endpoint of the file, for example {@code /q/ha/panel.js}
	 */
	String endpointOf(final String file) {
		return endpoint + "/" + file;
	}

	/**
	 * Returns the address that the browser opens, with the slash at the end, so the browser gets
	 * {@code index.html}.
	 *
	 * @return Address of the panel page, for example {@code /q/ha/}
	 */
	String page() {
		return absolutePath + "/";
	}
}
