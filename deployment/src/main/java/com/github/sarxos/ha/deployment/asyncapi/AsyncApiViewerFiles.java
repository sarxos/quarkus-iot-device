package com.github.sarxos.ha.deployment.asyncapi;

import java.util.ArrayList;
import java.util.List;

import com.github.sarxos.ha.deployment.utils.MvnpmPackage;
import com.github.sarxos.ha.deployment.utils.ResourceFolder;

import io.quarkus.vertx.http.deployment.spi.GeneratedStaticResourceBuildItem;


/**
 * Files of the page that shows the AsyncAPI document in a readable form, like the Swagger UI does
 * for OpenAPI. The page is a small one, in the {@code ha-asyncapi} folder. All the work is done by
 * the official AsyncAPI component, from the {@code org.mvnpm.at.asyncapi:react-component} dependency
 * of this module.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class AsyncApiViewerFiles {

	/**
	 * Folder of the page in the resources of this module.
	 */
	private static final ResourceFolder FOLDER = new ResourceFolder("ha-asyncapi");

	/**
	 * The package with the AsyncAPI component.
	 */
	private static final MvnpmPackage COMPONENT = new MvnpmPackage(
		"org.mvnpm.at.asyncapi",
		"react-component",
		"at/asyncapi/react-component");

	private AsyncApiViewerFiles() {
		// Shows documents of others, has no document of its own.
	}

	/**
	 * Makes static resources of the page and of the AsyncAPI component. The page refers to the
	 * component by the names in the {@code vendor} folder. The script is the build for a page
	 * without React, with React inside and with the parser that checks the document.
	 *
	 * @param asyncApi the document, which knows where the page is
	 * @return Static resources, one for each file
	 * @throws IllegalStateException when this module has no AsyncAPI component
	 */
	static List<GeneratedStaticResourceBuildItem> resources(final AsyncApiBuildItem asyncApi) {

		final var script = COMPONENT.read("browser/standalone/index.js");
		final var styles = COMPONENT.read("styles/default.min.css");
		final var resources = new ArrayList<GeneratedStaticResourceBuildItem>();

		resources.add(resource(asyncApi, "vendor/asyncapi.js", script));
		resources.add(resource(asyncApi, "vendor/asyncapi.css", styles));

		FOLDER.forEachFile((name, content) -> resources.add(resource(asyncApi, name, content)));

		return List.copyOf(resources);
	}

	/**
	 * Makes the static resource of one file.
	 *
	 * @param asyncApi the document, which knows where the page is
	 * @param name the name of the file, for example {@code main.js}
	 * @param content the bytes of the file
	 * @return Static resource of the file
	 */
	private static GeneratedStaticResourceBuildItem resource(
		final AsyncApiBuildItem asyncApi,
		final String name,
		final byte[] content) {

		final var endpoint = asyncApi.viewerEndpoint(name);

		return new GeneratedStaticResourceBuildItem(endpoint, content);
	}
}
