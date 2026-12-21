package com.github.sarxos.ha.deployment.panel;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.ArrayList;
import java.util.List;

import com.github.sarxos.ha.deployment.utils.MvnpmPackage;
import com.github.sarxos.ha.deployment.utils.ResourceFolder;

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
	private static final ResourceFolder FOLDER = new ResourceFolder("ha-panel");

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
	 * The Vue package.
	 */
	private static final MvnpmPackage VUE = new MvnpmPackage("org.mvnpm", "vue", "vue");

	/**
	 * Vue as one ES module with the template compiler, for browsers.
	 */
	private static final String VUE_MODULE = "dist/vue.esm-browser.prod.js";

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
		final var vue = resource(location, VUE_FILE, VUE.read(VUE_MODULE));

		resources.add(vue);

		FOLDER.forEachFile((name, content) -> {

			final var isIndex = INDEX.equals(name);
			final var bytes = isIndex ? page(content, location, devUiPath) : content;
			final var resource = resource(location, name, bytes);

			resources.add(resource);
		});

		return List.copyOf(resources);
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
