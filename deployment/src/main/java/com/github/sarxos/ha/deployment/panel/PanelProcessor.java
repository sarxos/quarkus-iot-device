package com.github.sarxos.ha.deployment.panel;

import static org.apache.commons.lang3.StringUtils.EMPTY;

import java.util.List;
import java.util.Optional;

import org.jboss.logging.Logger;

import com.github.sarxos.ha.runtime.WebSocketConfig;
import com.github.sarxos.ha.ws.DeviceWebSocket;
import com.github.sarxos.ha.ws.DeviceWebSocketCheck;

import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.LaunchModeBuildItem;
import io.quarkus.deployment.builditem.RunTimeConfigurationDefaultBuildItem;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.vertx.http.deployment.NonApplicationRootPathBuildItem;
import io.quarkus.vertx.http.deployment.devmode.NotFoundPageDisplayableEndpointBuildItem;
import io.quarkus.vertx.http.deployment.spi.GeneratedStaticResourceBuildItem;


/**
 * Adds the service panel, a generic web page that lists all devices and entities with live values
 * and controls switches and numbers. The panel is under the non-application root path, by default
 * {@code /q/ha/}. It talks to the WebSocket endpoint {@link DeviceWebSocket}, so it shows the same
 * values and sends the same commands as any other browser page.
 * <p>
 * The panel files are static resources of this module ({@link PanelFiles}). The build copies them
 * into the application, so no code runs at runtime to serve them. {@link IsPanelIncluded} decides
 * whether the build has the panel ({@link ServicePanelBuildItem}), so a production build has none
 * by default.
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
		the panel available under the HTTP root path.""";

	/**
	 * Path of the Dev UI under the non-application root path.
	 */
	private static final String DEV_UI_PATH = "dev-ui";

	/**
	 * Name of the HTTP permission and of the HTTP policy that protect the panel page.
	 */
	private static final String PERMISSION = "ha-panel";

	/**
	 * Name of the HTTP filter that sets the caching of the panel files.
	 */
	private static final String FILTER = "ha-panel";

	/**
	 * Roles that the panel page needs in production. It is the default value of
	 * {@code quarkus.http.auth.policy.ha-panel.roles-allowed}, and it works like this:
	 * <ul>
	 * <li>A role is a name that the login gives to a user, for example {@code operator}. The login
	 * extension of the application gives it. With {@code quarkus-elytron-security-properties-file}
	 * we set it per user, {@code quarkus.security.users.embedded.roles.alice=operator} (more roles
	 * separated by commas). With {@code quarkus-oidc} the roles come from a claim of the token, set
	 * by {@code quarkus.oidc.roles.role-claim-path}.</li>
	 * <li>The application names the needed roles once, in the runtime key
	 * {@code quarkus.iot-device.access.roles-allowed}, for example
	 * {@code quarkus.iot-device.access.roles-allowed=operator,admin}. A user needs one of
	 * them.</li>
	 * <li>This expression copies that key into the panel policy. {@link DeviceWebSocketCheck} reads
	 * the same key for the handshake, so the page and the WebSocket endpoint always need the same
	 * roles.</li>
	 * <li>Without the key the expression gives {@code **}, which in Quarkus means any user who
	 * logged in, with or without roles.</li>
	 * <li>Quarkus resolves the expression at runtime, so a change of the roles needs no new build.
	 * The application can also set the policy key itself, and then its value wins.</li>
	 * </ul>
	 */
	private static final String ROLES = "${quarkus.iot-device.access.roles-allowed:**}";

	/**
	 * Logger of the build. The Quarkus {@code Log} class works only in application code, which
	 * Quarkus changes at build time, so the build uses JBoss Logging directly.
	 */
	private static final Logger LOG = Logger.getLogger(PanelProcessor.class);

	/**
	 * Finds where the panel lives and tells other build steps that this build serves it. When the
	 * panel cannot be served ({@link PanelLocation#of(NonApplicationRootPathBuildItem)}), it logs a
	 * warning and the application starts without the panel.
	 *
	 * @param root the non-application root path
	 * @return The panel, {@code null} when it cannot be served
	 */
	@BuildStep(onlyIf = IsPanelIncluded.class)
	ServicePanelBuildItem doLocateServicePanel(final NonApplicationRootPathBuildItem root) {

		final var locationOpt = PanelLocation.of(root);

		if (locationOpt.isEmpty()) {

			final var path = PanelLocation.absolutePath(root);

			LOG.warnf(OUTSIDE_ROOT, path);

			return null;
		}

		final var location = locationOpt.get();

		return new ServicePanelBuildItem(location);
	}

	/**
	 * Adds the panel files and Vue as static resources under the non-application root path. In dev
	 * mode the page also gets the path of the Dev UI, so the panel inside the Dev UI can open a
	 * device class in the IDE.
	 *
	 * @param panel the panel
	 * @param root the non-application root path
	 * @param mode the mode of this build
	 * @return Static resources of the panel
	 */
	@BuildStep
	List<GeneratedStaticResourceBuildItem> doAddServicePanelFiles(
		final Optional<ServicePanelBuildItem> panel,
		final NonApplicationRootPathBuildItem root,
		final LaunchModeBuildItem mode) {

		if (panel.isEmpty()) {
			return List.of();
		}

		final var launch = mode.getLaunchMode();
		final var isDevelopment = launch == LaunchMode.DEVELOPMENT;
		final var devUiPath = isDevelopment ? root.resolvePath(DEV_UI_PATH) : EMPTY;
		final var location = panel
			.get()
			.location();

		return PanelFiles.resources(location, devUiPath);
	}

	/**
	 * Makes the browser check every panel file for a new version before each use, with a filter
	 * that adds {@code Cache-Control: no-cache}. By default Quarkus lets the browser keep static
	 * resources for a day. The panel is many files that import each other, so after an upgrade of
	 * the application the browser could mix old and new ones, and then the page stays empty. A file
	 * that did not change is not sent again. The application can change these values in its
	 * configuration.
	 *
	 * @param panel the panel
	 * @return Default values of the filter, empty when the build has no panel
	 */
	@BuildStep
	List<RunTimeConfigurationDefaultBuildItem> doCheckServicePanelFilesBeforeUse(final Optional<ServicePanelBuildItem> panel) {
		return panel
			.map(ServicePanelBuildItem::location)
			.map(PanelProcessor::noCacheFilter)
			.orElse(List.of());
	}

	/**
	 * Lists the panel on the dev mode page for a path that is not found, so the user finds its
	 * address there.
	 *
	 * @param panel the panel
	 * @return Endpoint of the panel page, {@code null} when the build has no panel
	 */
	@BuildStep
	NotFoundPageDisplayableEndpointBuildItem doListServicePanelEndpoint(final Optional<ServicePanelBuildItem> panel) {
		return panel
			.map(ServicePanelBuildItem::location)
			.map(PanelProcessor::endpoint)
			.orElse(null);
	}

	/**
	 * Protects the panel page in production with a login, by default values of
	 * {@code quarkus.http.auth.permission}. The WebSocket endpoint of the panel checks the login
	 * itself, but a browser asks for the login only when a page needs it, so the page needs it too.
	 * The application can change these values in its configuration. Nothing is added with
	 * {@code quarkus.iot-device.ws.allow-anonymous=true}, in dev mode and in tests.
	 *
	 * @param panel the panel
	 * @param mode the mode of this build
	 * @param wsConfig the build settings of the WebSocket endpoint
	 * @return Default values of the permission and its policy, empty when the page is open
	 */
	@BuildStep
	List<RunTimeConfigurationDefaultBuildItem> doProtectServicePanelPage(
		final Optional<ServicePanelBuildItem> panel,
		final LaunchModeBuildItem mode,
		final WebSocketConfig wsConfig) {

		final var launch = mode.getLaunchMode();
		final var isProductionLaunch = launch == LaunchMode.NORMAL;
		final var isAnonymousWsConnectionAllowed = wsConfig.allowAnonymous();
		final var isPanelPageServed = panel.isPresent();

		if (!isProductionLaunch || isAnonymousWsConnectionAllowed || !isPanelPageServed) {
			return List.of();
		}

		final var location = panel
			.get()
			.location();

		// The path must contain the HTTP root path, for example /app/q/ha. Quarkus adds the root
		// path only to permission paths without the slash at the start. With /q/ha alone the
		// permission would not match the panel, and the panel would open without a login.

		final var panelPath = location.absolutePath();

		// A permission takes a list of paths separated by commas. The first path, for example
		// /q/ha, is the panel address without the slash at the end. The second path, /q/ha/*,
		// is every address under it - the page /q/ha/ and its files, for example main.js. In
		// Quarkus a path that ends with /* matches the path and everything below it.

		final var paths = "%s,%s/*".formatted(panelPath, panelPath);

		final var roles = "quarkus.http.auth.policy.%s.roles-allowed".formatted(PERMISSION);

		return List.of(
			permission("paths", paths),
			permission("policy", PERMISSION),
			new RunTimeConfigurationDefaultBuildItem(roles, ROLES));
	}

	/**
	 * Makes default values of the filter that adds the {@code Cache-Control} header.
	 *
	 * @param location the location of the panel
	 * @return Default values of {@code quarkus.http.filter.ha-panel}
	 */
	private static List<RunTimeConfigurationDefaultBuildItem> noCacheFilter(final PanelLocation location) {

		final var filter = "quarkus.http.filter.%s".formatted(FILTER);
		final var files = "%s/.*".formatted(location.endpoint());

		return List.of(
			new RunTimeConfigurationDefaultBuildItem(filter + ".matches", files),
			new RunTimeConfigurationDefaultBuildItem(filter + ".header.\"Cache-Control\"", "no-cache"));
	}

	/**
	 * Makes a default value of one key of the panel permission.
	 *
	 * @param key the key in the permission, for example {@code paths}
	 * @param value the value
	 * @return Default value of {@code quarkus.http.auth.permission.ha-panel.<key>}
	 */
	private static RunTimeConfigurationDefaultBuildItem permission(final String key, final String value) {

		final var name = "quarkus.http.auth.permission.%s.%s".formatted(PERMISSION, key);

		return new RunTimeConfigurationDefaultBuildItem(name, value);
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
