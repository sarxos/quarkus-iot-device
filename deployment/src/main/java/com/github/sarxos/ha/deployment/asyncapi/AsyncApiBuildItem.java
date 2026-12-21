package com.github.sarxos.ha.deployment.asyncapi;

import com.github.sarxos.ha.deployment.panel.ServicePanelBuildItem;

import io.quarkus.builder.item.SimpleBuildItem;


/**
 * The AsyncAPI document that this build adds to the application. The document lives next to the
 * service panel, so the build has this item only when it serves the panel. Other build steps can
 * link to the document without knowing when it exists.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class AsyncApiBuildItem extends SimpleBuildItem {

	/**
	 * Name of the document next to the panel page.
	 */
	private static final String DOCUMENT = "asyncapi.json";

	/**
	 * Folder of the viewer next to the panel page.
	 */
	private static final String VIEWER = "asyncapi/";

	/**
	 * The panel, which knows the paths.
	 */
	private final ServicePanelBuildItem panel;

	/**
	 * Creates the item for a document next to the given panel.
	 *
	 * @param panel the service panel
	 */
	AsyncApiBuildItem(final ServicePanelBuildItem panel) {
		this.panel = panel;
	}

	/**
	 * Returns the address of the document.
	 *
	 * @return Address from the server root, for example {@code /q/ha/asyncapi.json}
	 */
	public String document() {
		return panel.page() + DOCUMENT;
	}

	/**
	 * Returns the address of the page that shows the document in a readable form. Only dev mode has
	 * this page.
	 *
	 * @return Address from the server root, for example {@code /q/ha/asyncapi/}
	 */
	public String viewer() {
		return panel.page() + VIEWER;
	}

	/**
	 * Returns the endpoint of the document. A route needs the path in this form.
	 *
	 * @return Endpoint from the HTTP root path, for example {@code /q/ha/asyncapi.json}
	 */
	String documentEndpoint() {
		return panel.endpointOf(DOCUMENT);
	}

	/**
	 * Returns the endpoint of one file of the viewer. A static resource needs the path in this form.
	 *
	 * @param file the name of the file, for example {@code main.js}
	 * @return Endpoint from the HTTP root path, for example {@code /q/ha/asyncapi/main.js}
	 */
	String viewerEndpoint(final String file) {
		return panel.endpointOf(VIEWER + file);
	}
}
