package com.github.sarxos.ha.deployment.panel;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import io.quarkus.vertx.http.deployment.spi.GeneratedStaticResourceBuildItem;


/**
 * Files of the service panel. They are resources of this module, in the {@code ha-panel} folder.
 * The build copies them into the application as static resources.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class PanelFiles {

	/**
	 * Folder of the panel files in the resources of this module.
	 */
	private static final String RESOURCES = "ha-panel/";

	/**
	 * Page that the browser gets for the panel path that ends with a slash.
	 */
	private static final String INDEX = "index.html";

	/**
	 * All panel files.
	 */
	private static final List<String> FILES = List.of(INDEX, "panel.js", "panel.css");

	/**
	 * Text in {@code index.html} that the build replaces with the path of the WebSocket endpoint.
	 * The path depends on {@code quarkus.http.root-path}, so the page cannot hold it.
	 */
	private static final String SOCKET_PATH_PLACEHOLDER = "{{socket-path}}";

	private PanelFiles() {
		// Only static methods here, nothing to keep in an instance.
	}

	/**
	 * Makes static resources of all panel files at the location of the panel.
	 *
	 * @param location the location of the panel
	 * @return Static resources, one for each file
	 * @throws IllegalStateException when this module has no such file
	 */
	static List<GeneratedStaticResourceBuildItem> resources(final PanelLocation location) {
		return FILES
			.stream()
			.map(file -> resource(location, file))
			.toList();
	}

	/**
	 * Makes the static resource of one panel file.
	 *
	 * @param location the location of the panel
	 * @param file the file name, for example {@code panel.js}
	 * @return Static resource of the file
	 */
	private static GeneratedStaticResourceBuildItem resource(final PanelLocation location, final String file) {

		final var endpoint = location.endpointOf(file);
		final var socketPath = location.socketPath();
		final var content = content(file, socketPath);

		return new GeneratedStaticResourceBuildItem(endpoint, content);
	}

	/**
	 * Reads one panel file. In {@code index.html} it replaces the placeholder with the path of the
	 * WebSocket endpoint.
	 *
	 * @param file the file name, for example {@code panel.js}
	 * @param socketPath the path of the WebSocket endpoint, for example {@code /ws/device}
	 * @return Content of the file
	 */
	private static byte[] content(final String file, final String socketPath) {

		final var bytes = read(file);
		final var index = INDEX.equals(file);

		if (!index) {
			return bytes;
		}

		final var page = new String(bytes, UTF_8);
		final var replaced = page.replace(SOCKET_PATH_PLACEHOLDER, socketPath);

		return replaced.getBytes(UTF_8);
	}

	/**
	 * Reads the bytes of one panel file from the resources of this module.
	 *
	 * @param file the file name
	 * @return Bytes of the file
	 * @throws IllegalStateException when this module has no such file
	 */
	private static byte[] read(final String file) {

		final var loader = PanelFiles.class.getClassLoader();
		final var name = RESOURCES + file;

		try (final var stream = loader.getResourceAsStream(name)) {

			// The file is part of this module, so it is missing only after a broken build.
			if (stream == null) {
				throw new IllegalStateException("The service panel file " + name + " is missing");
			}

			return stream.readAllBytes();

		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read the service panel file " + name, e);
		}
	}
}
