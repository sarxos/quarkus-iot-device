package com.github.sarxos.ha.deployment.devui;

import java.util.List;

import com.github.sarxos.ha.deployment.DeviceClassBuildItem;
import com.github.sarxos.ha.dev.HaJsonRpcService;

import io.quarkus.deployment.IsLocalDevelopment;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.devjsonrpc.spi.JsonRPCProvidersBuildItem;
import io.quarkus.devui.spi.page.CardPageBuildItem;
import io.quarkus.devui.spi.page.Page;


/**
 * Adds the Home Assistant card to the Dev UI. The card lists devices and entities with their
 * current values, and it updates them live.
 * <p>
 * The steps run only in local dev mode. The JSON-RPC service lives in the
 * {@code quarkus-home-assistant-dev} module. Quarkus adds this module to the application only in
 * dev mode, so a production build must not refer to it.
 *
 * @author Bartosz Firyn (sarxos)
 */
class HaDevUiProcessor {

	/**
	 * Logo for the dark theme, from the {@code dev-ui} resources.
	 */
	static final String DARK_LOGO = "ha_logo_dark.svg";

	/**
	 * Logo for the light theme, from the {@code dev-ui} resources.
	 */
	static final String LIGHT_LOGO = "ha_logo_light.svg";

	/**
	 * Creates the card with one page and a logo. The label of the page shows the number of devices.
	 *
	 * @param devices the device classes
	 * @return Card for the Dev UI
	 */
	@BuildStep(onlyIf = IsLocalDevelopment.class)
	CardPageBuildItem doCreateDevUiCard(final List<DeviceClassBuildItem> devices) {

		final var count = String.valueOf(devices.size());
		final var page = Page
			.webComponentPageBuilder()
			.title("Devices")
			.icon("font-awesome-solid:house-signal")
			.componentLink("qwc-ha-devices.js")
			.staticLabel(count);

		final var card = new CardPageBuildItem();

		card.setLogo(DARK_LOGO, LIGHT_LOGO);
		card.addPage(page);

		return card;
	}

	/**
	 * Provides the JSON-RPC service that gives data to the card.
	 *
	 * @return JSON-RPC provider
	 */
	@BuildStep(onlyIf = IsLocalDevelopment.class)
	JsonRPCProvidersBuildItem doProvideDevUiJsonRpcService() {
		return new JsonRPCProvidersBuildItem(HaJsonRpcService.class);
	}
}
