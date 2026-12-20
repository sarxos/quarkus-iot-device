package com.github.sarxos.ha.deployment.panel;

import java.util.List;

import org.jboss.logging.Logger;

import com.github.sarxos.ha.ws.DeviceSocket;

import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.vertx.http.deployment.NonApplicationRootPathBuildItem;
import io.quarkus.vertx.http.deployment.devmode.NotFoundPageDisplayableEndpointBuildItem;
import io.quarkus.vertx.http.deployment.spi.GeneratedStaticResourceBuildItem;


/**
 * Adds the service panel, a generic web page that lists all devices and entities with live values
 * and controls switches and numbers. The panel is under the non-application root path, by default
 * {@code /q/ha/}. It talks to the WebSocket endpoint {@link DeviceSocket}, so it shows the same
 * values and sends the same commands as any other browser page.
 * <p>
 * The panel files are static resources of this module ({@link PanelFiles}). The build copies them
 * into the application, so no code runs at runtime to serve them. The steps run only when
 * {@link IsPanelIncluded} allows it, so a production build has no panel by default.
 *
 * @author Bartosz Firyn (sarxos)
 */
class PanelProcessor {

	/**
	 * Description of the panel on the dev mode page for a path that is not found.
	 */
	private static final String DESCRIPTION = "Devices service panel";

	/**
	 * Value for {@link NotFoundPageDisplayableEndpointBuildItem} that says the endpoint path already
	 * contains the HTTP root path.
	 */
	private static final boolean ABSOLUTE_PATH = true;

	/**
	 * Warning for a panel path outside the HTTP root path of the application.
	 */
	private static final String OUTSIDE_ROOT = """
		The devices service panel is not available. Its path %s is outside \
		quarkus.http.root-path. Use a relative quarkus.http.non-application-root-path to have \
		the panel.""";

	/**
	 * Logger of the build. The Quarkus {@code Log} class works only in application code, which
	 * Quarkus changes at build time, so the build uses JBoss Logging directly.
	 */
	private static final Logger LOG = Logger.getLogger(PanelProcessor.class);

	/**
	 * Adds the panel files as static resources under the non-application root path. When the
	 * panel cannot be served there ({@link PanelLocation#of(NonApplicationRootPathBuildItem)}), it
	 * logs a warning and the application starts without the panel.
	 *
	 * @param root the non-application root path
	 * @return Static resources of the panel, empty when the panel cannot be served
	 */
	@BuildStep(onlyIf = IsPanelIncluded.class)
	List<GeneratedStaticResourceBuildItem> doAddServicePanelFiles(final NonApplicationRootPathBuildItem root) {

		final var location = PanelLocation.of(root);
		final var missing = location.isEmpty();

		if (missing) {

			final var path = PanelLocation.absolutePath(root);

			LOG.warnf(OUTSIDE_ROOT, path);

			return List.of();
		}

		final var found = location.get();

		return PanelFiles.resources(found);
	}

	/**
	 * Lists the panel on the dev mode page for a path that is not found, so the user finds its
	 * address there.
	 *
	 * @param root the non-application root path
	 * @return Endpoint of the panel page, {@code null} when the panel cannot be served
	 */
	@BuildStep(onlyIf = IsPanelIncluded.class)
	NotFoundPageDisplayableEndpointBuildItem doListServicePanelEndpoint(final NonApplicationRootPathBuildItem root) {
		return PanelLocation
			.of(root)
			.map(PanelProcessor::endpoint)
			.orElse(null);
	}

	/**
	 * Makes the endpoint item of the panel page.
	 *
	 * @param location the location of the panel
	 * @return Endpoint item with the panel page and its description
	 */
	private static NotFoundPageDisplayableEndpointBuildItem endpoint(final PanelLocation location) {

		final var page = location.page();

		return new NotFoundPageDisplayableEndpointBuildItem(page, DESCRIPTION, ABSOLUTE_PATH);
	}
}
