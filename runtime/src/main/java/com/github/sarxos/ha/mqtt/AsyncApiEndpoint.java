package com.github.sarxos.ha.mqtt;

import static io.vertx.core.http.HttpHeaders.CONTENT_TYPE;

import com.github.sarxos.ha.ws.AnonymousAccess;

import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Serves the AsyncAPI document over HTTP. The build removes this bean from an application without
 * the service panel, for example a production build with the default configuration, and then the
 * path returns 404.
 * <p>
 * In production the path needs the same login as the panel. The build protects every path under the
 * panel address, so there is no check of the login here. Without a login the endpoint checks the
 * host name, like the WebSocket endpoint does ({@link AnonymousAccess}). A browser sends no
 * {@code Origin} header when a page reads its own host, so the check applies to every client, also
 * to a script.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class AsyncApiEndpoint {

	/**
	 * Content type of the document. AsyncAPI has its own type, but a browser downloads a type it
	 * does not know instead of showing it.
	 */
	private static final String JSON = "application/json";

	/**
	 * HTTP status for a request with a public host name and without a login.
	 */
	private static final int FORBIDDEN = 403;

	@Inject
	AsyncApiDocument document;

	@Inject
	AsyncApiLocation location;

	@Inject
	AnonymousAccess anonymousAccess;

	/**
	 * Adds the route of the document when the HTTP server starts. The handler that sends the
	 * document is blocking, because reading the devices waits for the lock of the registry, and this
	 * must not stop the Vert.x event loop.
	 *
	 * @param router the main router of the application
	 */
	void onRouter(@Observes final Router router) {
		router
			.get(location.path())
			.handler(this::checkHost)
			.blockingHandler(this::respond);
	}

	/**
	 * Lets the request go on, or rejects it with 403 when it needs no login and its host name is
	 * public and not configured.
	 *
	 * @param context the HTTP request and its response
	 */
	private void checkHost(final RoutingContext context) {

		final var request = context.request();
		final var isAllowed = anonymousAccess.isLoginRequired() || anonymousAccess.isHostAllowed(request);

		if (isAllowed) {
			context.next();
			return;
		}

		context
			.response()
			.setStatusCode(FORBIDDEN)
			.end();
	}

	/**
	 * Sends the document. It is made again for each request.
	 *
	 * @param context the HTTP request and its response
	 */
	private void respond(final RoutingContext context) {

		final var json = document.json();

		context
			.response()
			.putHeader(CONTENT_TYPE, JSON)
			.end(json);
	}
}
