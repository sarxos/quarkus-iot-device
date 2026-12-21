package com.github.sarxos.ha.deployment.devui;

import java.util.List;
import java.util.Optional;

import com.github.sarxos.ha.deployment.DeviceClassBuildItem;
import com.github.sarxos.ha.deployment.asyncapi.AsyncApiBuildItem;
import com.github.sarxos.ha.deployment.panel.ServicePanelBuildItem;
import com.github.sarxos.ha.dev.HaJsonRpcService;

import io.quarkus.deployment.IsLocalDevelopment;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.devjsonrpc.spi.JsonRPCProvidersBuildItem;
import io.quarkus.devui.spi.page.CardPageBuildItem;
import io.quarkus.devui.spi.page.Page;
import io.quarkus.devui.spi.page.PageBuilder;


/**
 * Adds the Home Assistant card to the Dev UI. The card has four pages:
 * <ul>
 * <li>Devices - the service panel, embedded like the Swagger UI. It is the same page that the
 * application serves on its own address, so there is only one user interface of the devices.</li>
 * <li>Lovelace - dashboard cards for Home Assistant, a page only for the Dev UI.</li>
 * <li>AsyncAPI - the MQTT topics of the devices in a readable form.</li>
 * <li>AsyncAPI Spec - the same document as JSON, for other tools.</li>
 * </ul>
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
	 * Creates the card with its pages and a logo.
	 *
	 * @param devices the device classes
	 * @param panel the service panel, empty when this build has none
	 * @param asyncApi the AsyncAPI document, empty when this build has none
	 * @return Card for the Dev UI
	 */
	@BuildStep(onlyIf = IsLocalDevelopment.class)
	CardPageBuildItem doCreateDevUiCard(
		final List<DeviceClassBuildItem> devices,
		final Optional<ServicePanelBuildItem> panel,
		final Optional<AsyncApiBuildItem> asyncApi) {

		final var card = new CardPageBuildItem();

		card.setLogo(DARK_LOGO, LIGHT_LOGO);

		panel
			.map(found -> devicesPage(found, devices))
			.ifPresent(card::addPage);

		card.addPage(lovelacePage());

		asyncApi
			.map(HaDevUiProcessor::asyncApiPage)
			.ifPresent(card::addPage);

		asyncApi
			.map(HaDevUiProcessor::asyncApiSpecPage)
			.ifPresent(card::addPage);

		return card;
	}

	/**
	 * Makes the page with the service panel. Its label shows the number of devices.
	 *
	 * @param panel the service panel
	 * @param devices the device classes
	 * @return Page that embeds the panel
	 */
	private static PageBuilder<?> devicesPage(
		final ServicePanelBuildItem panel,
		final List<DeviceClassBuildItem> devices) {

		final var url = panel.page();
		final var count = String.valueOf(devices.size());

		return Page
			.externalPageBuilder("Devices")
			.icon("font-awesome-solid:house-signal")
			.staticLabel(count)
			.url(url)
			.isHtmlContent();
	}

	/**
	 * Makes the page with the dashboard cards of the devices.
	 *
	 * @return Page with a web component of this module
	 */
	private static PageBuilder<?> lovelacePage() {
		return Page
			.webComponentPageBuilder()
			.title("Lovelace")
			.icon("font-awesome-solid:table-columns")
			.componentLink("qwc-ha-lovelace.js");
	}

	/**
	 * Makes the page that shows the AsyncAPI document in a readable form.
	 *
	 * @param asyncApi the document
	 * @return Page that embeds the viewer
	 */
	private static PageBuilder<?> asyncApiPage(final AsyncApiBuildItem asyncApi) {

		final var url = asyncApi.viewer();

		return Page
			.externalPageBuilder("AsyncAPI")
			.icon("font-awesome-solid:tower-broadcast")
			.url(url)
			.isHtmlContent();
	}

	/**
	 * Makes the page with the AsyncAPI document itself. The Dev UI shows the JSON and a link that
	 * opens the document in the browser.
	 *
	 * @param asyncApi the document
	 * @return Page that embeds the document
	 */
	private static PageBuilder<?> asyncApiSpecPage(final AsyncApiBuildItem asyncApi) {

		final var url = asyncApi.document();

		return Page
			.externalPageBuilder("AsyncAPI Spec")
			.icon("font-awesome-solid:file-code")
			.url(url)
			.isJsonContent();
	}

	/**
	 * Provides the JSON-RPC service, for the Lovelace page and for Dev MCP.
	 *
	 * @return JSON-RPC provider
	 */
	@BuildStep(onlyIf = IsLocalDevelopment.class)
	JsonRPCProvidersBuildItem doProvideDevUiJsonRpcService() {
		return new JsonRPCProvidersBuildItem(HaJsonRpcService.class);
	}
}
