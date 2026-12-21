package com.github.sarxos.ha.deployment.panel;

import java.util.List;

import org.jboss.logging.Logger;

import com.github.sarxos.ha.runtime.WebSocketConfig;
import com.github.sarxos.ha.ws.DeviceWebSocketCheck;
import com.github.sarxos.ha.ws.DeviceWebSocket;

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
		the panel available under the HTTP root path.""";

	/**
	 * Name of the HTTP permission and of the HTTP policy that protect the panel page.
	 */
	private static final String PERMISSION = "ha-panel";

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
	 * {@code ha.access.roles-allowed}, for example {@code ha.access.roles-allowed=operator,admin}. A
	 * user needs one of them.</li>
	 * <li>This expression copies that key into the panel policy. {@link DeviceWebSocketCheck} reads
	 * the same key for the handshake, so the page and the WebSocket endpoint always need the same
	 * roles.</li>
	 * <li>Without the key the expression gives {@code **}, which in Quarkus means any user who
	 * logged in, with or without roles.</li>
	 * <li>Quarkus resolves the expression at runtime, so a change of the roles needs no new build.
	 * The application can also set the policy key itself, and then its value wins.</li>
	 * </ul>
	 */
	private static final String ROLES = "${ha.access.roles-allowed:**}";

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
	 * Protects the panel page in production with a login, by default values of
	 * {@code quarkus.http.auth.permission}. The WebSocket endpoint of the panel checks the login
	 * itself, but a browser asks for the login only when a page needs it, so the page needs it too.
	 * The application can change these values in its configuration. Nothing is added with
	 * {@code ha.ws.allow-anonymous=true}, in dev mode and in tests.
	 *
	 * @param root the non-application root path
	 * @param mode the mode of this build
	 * @param wsConfig the build settings of the WebSocket endpoint
	 * @return Default values of the permission and its policy, empty when the page is open
	 */
	@BuildStep(onlyIf = IsPanelIncluded.class)
	List<RunTimeConfigurationDefaultBuildItem> doProtectServicePanelPage(
		final NonApplicationRootPathBuildItem root,
		final LaunchModeBuildItem mode,
		final WebSocketConfig wsConfig) {

		final var launch = mode.getLaunchMode();
		final var isProductionLaunch = launch == LaunchMode.NORMAL;
		final var isAnonymousWsConnectionAllowed = wsConfig.allowAnonymous();
		final var locationOpt = PanelLocation.of(root);

		// The location is empty when the non-application root path is outside the HTTP root
		// path. Then the build serves no panel page, so there is nothing to protect.

		final var isPanelPageServed = locationOpt.isPresent();

		if (!isProductionLaunch || isAnonymousWsConnectionAllowed || !isPanelPageServed) {
			return List.of();
		}

		final var location = locationOpt.get();
		final var endpoint = location.endpoint();

		// A permission takes a list of paths separated by commas. The first path, for example
		// /q/ha, is the panel address without the slash at the end. The second path, /q/ha/*,
		// is every address under it - the page /q/ha/ and its files panel.js and panel.css. In
		// Quarkus a path that ends with /* matches the path and everything below it.

		final var paths = "%s,%s/*".formatted(endpoint, endpoint);

		final var roles = "quarkus.http.auth.policy.%s.roles-allowed".formatted(PERMISSION);

		return List.of(
			permission("paths", paths),
			permission("policy", PERMISSION),
			new RunTimeConfigurationDefaultBuildItem(roles, ROLES));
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
