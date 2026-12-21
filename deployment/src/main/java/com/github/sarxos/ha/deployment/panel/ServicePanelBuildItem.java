package com.github.sarxos.ha.deployment.panel;

import io.quarkus.builder.item.SimpleBuildItem;


/**
 * The service panel that this build adds to the application. The build has this item only when it
 * serves the panel, so other build steps can link to the panel without knowing when it exists.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class ServicePanelBuildItem extends SimpleBuildItem {

	/**
	 * Where the panel lives.
	 */
	private final PanelLocation location;

	/**
	 * Creates the item for a panel at the given location.
	 *
	 * @param location where the panel lives
	 */
	ServicePanelBuildItem(final PanelLocation location) {
		this.location = location;
	}

	/**
	 * Returns where the panel lives.
	 *
	 * @return Location of the panel
	 */
	PanelLocation location() {
		return location;
	}

	/**
	 * Returns the address that the browser opens to see the panel.
	 *
	 * @return Address of the panel page from the server root, for example {@code /q/ha/}
	 */
	public String page() {
		return location.page();
	}
}
