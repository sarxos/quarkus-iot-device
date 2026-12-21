package com.github.sarxos.ha.deployment.panel;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.stream.Collectors.joining;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.BiConsumer;
import java.util.stream.StreamSupport;

import io.quarkus.runtime.util.ClassPathUtils;
import io.quarkus.vertx.http.deployment.spi.GeneratedStaticResourceBuildItem;


/**
 * Files of the service panel. The panel is a Vue application made of plain ES modules, which the
 * browser loads without a bundler. The files are resources of this module, in the {@code ha-panel}
 * folder. The build copies the whole folder into the application as static resources, so a new
 * file needs no change here.
 * <p>
 * Vue itself comes from the {@code org.mvnpm:vue} dependency of this module. The build copies only
 * one file of it, so the application does not get the Vue package.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class PanelFiles {

	/**
	 * Folder of the panel files in the resources of this module.
	 */
	private static final String FOLDER = "ha-panel";

	/**
	 * Page that the browser gets for the panel path that ends with a slash. It is the only file with
	 * placeholders.
	 */
	private static final String INDEX = "index.html";

	/**
	 * Text in {@code index.html} that the build replaces with the path of the WebSocket endpoint.
	 * The path depends on {@code quarkus.http.root-path}, so the page cannot hold it.
	 */
	private static final String WS_PATH_PLACEHOLDER = "{{ws-path}}";

	/**
	 * Text in {@code index.html} that the build replaces with the path of the Dev UI. The path is
	 * empty outside dev mode, and then the panel does not use the Dev UI.
	 */
	private static final String DEV_UI_PATH_PLACEHOLDER = "{{dev-ui-path}}";

	/**
	 * File of the panel that holds Vue. The import map of {@code index.html} points to it.
	 */
	private static final String VUE_FILE = "vendor/vue.esm-browser.prod.js";

	/**
	 * Resource with the version of the Vue package.
	 */
	private static final String VUE_POM = "META-INF/maven/org.mvnpm/vue/pom.properties";

	/**
	 * Vue as one ES module with the template compiler, for browsers. The version is part of the
	 * path, for example {@code 3.5.48}.
	 */
	private static final String VUE_RESOURCE = "META-INF/resources/_static/vue/%s/dist/vue.esm-browser.prod.js";

	private PanelFiles() {
		// Only static methods here, nothing to keep in an instance.
	}

	/**
	 * Makes static resources of all panel files and of Vue at the location of the panel.
	 *
	 * @param location the location of the panel
	 * @param devUiPath the path of the Dev UI, empty outside dev mode
	 * @return Static resources, one for each file
	 * @throws IllegalStateException when this module has no Vue
	 */
	static List<GeneratedStaticResourceBuildItem> resources(final PanelLocation location, final String devUiPath) {

		final var resources = new ArrayList<GeneratedStaticResourceBuildItem>();
		final var vue = resource(location, VUE_FILE, vue());

		resources.add(vue);

		forEachFile((name, content) -> {

			final var isIndex = INDEX.equals(name);
			final var bytes = isIndex ? page(content, location, devUiPath) : content;
			final var resource = resource(location, name, bytes);

			resources.add(resource);
		});

		return List.copyOf(resources);
	}

	/**
	 * Runs the action for every file in the panel folder. The folder is a directory in this
	 * project, and an entry of a JAR in a released extension.
	 *
	 * @param action the action, it gets the name in the panel folder and the bytes of the file
	 */
	private static void forEachFile(final BiConsumer<String, byte[]> action) {

		final var loader = PanelFiles.class.getClassLoader();

		try {
			ClassPathUtils.consumeAsPaths(loader, FOLDER, folder -> walk(folder, action));
		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read the service panel files", e);
		}
	}

	/**
	 * Runs the action for every file under one folder.
	 *
	 * @param folder the panel folder
	 * @param action the action, it gets the name in the panel folder and the bytes of the file
	 */
	private static void walk(final Path folder, final BiConsumer<String, byte[]> action) {
		try (final var paths = Files.walk(folder)) {

			final var files = paths
				.filter(Files::isRegularFile)
				.sorted()
				.toList();

			for (final var file : files) {

				final var name = name(folder, file);
				final var content = Files.readAllBytes(file);

				action.accept(name, content);
			}

		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read the service panel files in " + folder, e);
		}
	}

	/**
	 * Returns the name of a file inside the panel folder, with a slash between folders on every
	 * system.
	 *
	 * @param folder the panel folder
	 * @param file the file in it
	 * @return Name of the file, for example {@code components/App.js}
	 */
	private static String name(final Path folder, final Path file) {

		final var relative = folder.relativize(file);
		final var parts = StreamSupport.stream(relative.spliterator(), false);

		return parts
			.map(Path::toString)
			.collect(joining("/"));
	}

	/**
	 * Fills the placeholders of {@code index.html}.
	 *
	 * @param content the bytes of the page
	 * @param location the location of the panel
	 * @param devUiPath the path of the Dev UI, empty outside dev mode
	 * @return Bytes of the filled page
	 */
	private static byte[] page(final byte[] content, final PanelLocation location, final String devUiPath) {

		final var wsPath = location.wsPath();
		final var page = new String(content, UTF_8);
		final var filled = page
			.replace(WS_PATH_PLACEHOLDER, wsPath)
			.replace(DEV_UI_PATH_PLACEHOLDER, devUiPath);

		return filled.getBytes(UTF_8);
	}

	/**
	 * Reads Vue from the {@code org.mvnpm:vue} dependency.
	 *
	 * @return Bytes of Vue
	 * @throws IllegalStateException when the dependency is missing
	 */
	private static byte[] vue() {

		final var properties = new Properties();
		final var pom = read(VUE_POM);
		final var text = new String(pom, UTF_8);

		try (final var reader = new StringReader(text)) {
			properties.load(reader);
		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read the version of Vue", e);
		}

		final var version = properties.getProperty("version");
		final var path = VUE_RESOURCE.formatted(version);

		return read(path);
	}

	/**
	 * Reads a resource from the class path of the build.
	 *
	 * @param path the path of the resource
	 * @return Bytes of the resource
	 * @throws IllegalStateException when the resource is missing
	 */
	private static byte[] read(final String path) {

		final var loader = PanelFiles.class.getClassLoader();

		try (final var stream = loader.getResourceAsStream(path)) {

			if (stream == null) {
				throw new IllegalStateException("""
					The service panel needs %s from the org.mvnpm:vue dependency of the Home Assistant \
					extension, but it is missing.""".formatted(path));
			}

			return stream.readAllBytes();

		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read " + path, e);
		}
	}

	/**
	 * Makes the static resource of one panel file.
	 *
	 * @param location the location of the panel
	 * @param name the name of the file, for example {@code main.js}
	 * @param content the bytes of the file
	 * @return Static resource of the file
	 */
	private static GeneratedStaticResourceBuildItem resource(
		final PanelLocation location,
		final String name,
		final byte[] content) {

		final var endpoint = location.endpointOf(name);

		return new GeneratedStaticResourceBuildItem(endpoint, content);
	}
}
