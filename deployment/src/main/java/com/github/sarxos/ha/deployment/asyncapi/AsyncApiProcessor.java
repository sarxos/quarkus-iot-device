package com.github.sarxos.ha.deployment.asyncapi;

import static io.quarkus.core.Phase.STATIC_INIT;

import java.util.List;
import java.util.Optional;

import com.github.sarxos.ha.deployment.panel.ServicePanelBuildItem;
import com.github.sarxos.ha.mqtt.AsyncApiDocument;
import com.github.sarxos.ha.mqtt.AsyncApiEndpoint;
import com.github.sarxos.ha.mqtt.AsyncApiLocation;

import io.quarkus.arc.deployment.ExcludedTypeBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.IsLocalDevelopment;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.vertx.http.deployment.spi.GeneratedStaticResourceBuildItem;
import io.quarkus.vertx.http.deployment.devmode.NotFoundPageDisplayableEndpointBuildItem;
import jakarta.inject.Singleton;


/**
 * Adds the AsyncAPI document of the MQTT topics to the application. The document itself is made at
 * runtime ({@link AsyncApiDocument}). The build decides whether the application has it and where:
 * <ul>
 * <li>The document exists when the service panel does ({@link ServicePanelBuildItem}) - in dev mode,
 * in tests, and in production with {@code ha.panel.always-include=true}.</li>
 * <li>It lives under the address of the panel, so the login and the caching that the build sets
 * for the panel work for it too.</li>
 * <li>Dev mode also has a page that shows the document in a readable form. The viewer is large, so
 * no other build gets it.</li>
 * </ul>
 *
 * @author Bartosz Firyn (sarxos)
 */
class AsyncApiProcessor {

	/**
	 * Description of the document on the dev mode page for a path that is not found.
	 */
	private static final String DESCRIPTION = "AsyncAPI document of the MQTT topics";

	/**
	 * Value for {@link NotFoundPageDisplayableEndpointBuildItem} that says the endpoint path already
	 * contains the HTTP root path.
	 */
	private static final boolean ABSOLUTE_PATH = true;

	/**
	 * Tells other build steps that this build serves the document.
	 *
	 * @param panel the service panel
	 * @return The document, {@code null} when the build has no panel
	 */
	@BuildStep
	AsyncApiBuildItem doLocateAsyncApiDocument(final Optional<ServicePanelBuildItem> panel) {
		return panel
			.map(AsyncApiBuildItem::new)
			.orElse(null);
	}

	/**
	 * Removes the endpoint from a build without the document. The endpoint is not a bean then, so it
	 * adds no route, and the path returns 404.
	 *
	 * @param asyncApi the document
	 * @return Type excluded from the beans, {@code null} when the build serves the document
	 */
	@BuildStep
	ExcludedTypeBuildItem doExcludeAsyncApiEndpoint(final Optional<AsyncApiBuildItem> asyncApi) {

		final var isServed = asyncApi.isPresent();

		if (isServed) {
			return null;
		}

		return new ExcludedTypeBuildItem(AsyncApiEndpoint.class.getName());
	}

	/**
	 * Defines a static init service with the path of the document, which only the build knows. The
	 * {@link AsyncApiLocation} synthetic bean is created in
	 * {@link #doCreateAsyncApiLocationSyntheticBean}.
	 *
	 * @param registrar the registrar of startup services
	 * @param asyncApi the document
	 */
	@BuildStep
	void doRecordAsyncApiLocationService(
		final ServiceRegistrar registrar,
		final Optional<AsyncApiBuildItem> asyncApi) {

		if (asyncApi.isEmpty()) {
			return;
		}

		final var endpoint = asyncApi
			.get()
			.documentEndpoint();

		registrar
			.forService(AsyncApiLocation.class)
			.atPhase(STATIC_INIT)
			.onStart(_ -> new AsyncApiLocation(endpoint));
	}

	/**
	 * Declares {@link AsyncApiLocation} as a synthetic singleton bean. The bean takes its instance
	 * from the service defined in {@link #doRecordAsyncApiLocationService}.
	 *
	 * @param asyncApi the document
	 * @return Synthetic bean of the location, {@code null} when the build has no document
	 */
	@BuildStep
	SyntheticBeanBuildItem doCreateAsyncApiLocationSyntheticBean(final Optional<AsyncApiBuildItem> asyncApi) {

		if (asyncApi.isEmpty()) {
			return null;
		}

		return SyntheticBeanBuildItem
			.configure(AsyncApiLocation.class)
			.scope(Singleton.class)
			.serviceValue(AsyncApiLocation.class)
			.done();
	}

	/**
	 * Lists the document on the dev mode page for a path that is not found, so the user finds its
	 * address there.
	 *
	 * @param asyncApi the document
	 * @return Endpoint of the document, {@code null} when the build has no document
	 */
	@BuildStep
	NotFoundPageDisplayableEndpointBuildItem doListAsyncApiEndpoint(final Optional<AsyncApiBuildItem> asyncApi) {
		return asyncApi
			.map(AsyncApiBuildItem::document)
			.map(document -> new NotFoundPageDisplayableEndpointBuildItem(document, DESCRIPTION, ABSOLUTE_PATH))
			.orElse(null);
	}

	/**
	 * Adds the page that shows the document in a readable form, for the Dev UI.
	 *
	 * @param asyncApi the document
	 * @return Static resources of the page, empty when the build has no document
	 */
	@BuildStep(onlyIf = IsLocalDevelopment.class)
	List<GeneratedStaticResourceBuildItem> doAddAsyncApiViewerFiles(final Optional<AsyncApiBuildItem> asyncApi) {
		return asyncApi
			.map(AsyncApiViewerFiles::resources)
			.orElse(List.of());
	}
}
