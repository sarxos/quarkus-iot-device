package com.github.sarxos.ha.deployment.testutils;

import static io.netty.handler.codec.http.HttpHeaderNames.WWW_AUTHENTICATE;
import static java.net.http.HttpClient.newHttpClient;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;


/**
 * Opens the device endpoint like a browser or a script would, with chosen headers, and tells what
 * the server answered.
 */
public final class WebSocketClient {

	/**
	 * Status of a handshake that the server accepted.
	 */
	public static final int SWITCHING_PROTOCOLS = 101;

	/**
	 * Address of the endpoint in a started test or production application.
	 */
	public static final URI WEB_SOCKET = URI.create("ws://localhost:8081/ws/device");

	/**
	 * Address of the service panel in a started test or production application.
	 */
	public static final URI PANEL = URI.create("http://localhost:8081/q/ha/");

	/**
	 * Points MQTT to a closed port, so a production application never talks to a real broker.
	 */
	public static final Map<String, String> NO_BROKER = Map.of(
		"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
		"mp.messaging.connector.smallrye-mqtt.port", "1");

	/**
	 * Origin of a page of another host.
	 */
	public static final String EVIL = "https://evil.example.com";

	/**
	 * First message of a rejected handshake. The server sends messages only after it accepts one.
	 */
	private static final String NO_MESSAGE = null;

	/**
	 * Challenge of an answer that does not ask for a login.
	 */
	private static final String NO_CHALLENGE = null;

	/**
	 * Name of the header with which a server asks a browser for a login. It is in lower case, and
	 * HTTP header names do not depend on the case.
	 */
	private static final String CHALLENGE_HEADER = WWW_AUTHENTICATE.toString();

	/**
	 * Seconds to wait for the handshake and the first message.
	 */
	private static final long TIMEOUT = 10;

	/**
	 * Encoder of Basic login credentials.
	 */
	private static final Base64.Encoder BASE64 = Base64.getEncoder();

	/**
	 * Milliseconds to wait for the status line of a raw handshake.
	 */
	private static final int READ_TIMEOUT = 10_000;

	/**
	 * Result of a handshake.
	 *
	 * @param status the HTTP status, 101 when the server accepted the handshake
	 * @param message the first message from the server, null when the handshake was rejected
	 * @param challenge the {@code WWW-Authenticate} header, null when the server did not send it
	 */
	public record Handshake(int status, String message, String challenge) {
	}

	/**
	 * Not used, the class has only static methods.
	 */
	private WebSocketClient() {
	}

	/**
	 * Opens the endpoint, reads the first message and closes the connection.
	 *
	 * @param headers the headers of the handshake, for example {@code Origin}
	 * @return Status and first message
	 * @throws Exception when the server does not answer
	 */
	public static Handshake open(final Map<String, String> headers) throws Exception {
		return open(WEB_SOCKET, headers);
	}

	/**
	 * Opens the endpoint at the given address, reads the first message and closes the connection. An
	 * application with its own HTTP root path has the endpoint at another address than
	 * {@link #WEB_SOCKET}.
	 *
	 * @param uri the address of the endpoint
	 * @param headers the headers of the handshake, for example {@code Origin}
	 * @return Status and first message
	 * @throws Exception when the server does not answer
	 */
	public static Handshake open(final URI uri, final Map<String, String> headers) throws Exception {
		return open(uri, builder -> headers.forEach(builder::header));
	}

	/**
	 * Opens the endpoint with a list of subprotocols, the only part of a handshake that JavaScript
	 * on a page can set.
	 *
	 * @param preferred the first subprotocol
	 * @param others the other subprotocols
	 * @return Status and first message
	 * @throws Exception when the server does not answer
	 */
	public static Handshake openWithSubprotocols(final String preferred, final String... others) throws Exception {
		return open(WEB_SOCKET, builder -> builder.subprotocols(preferred, others));
	}

	/**
	 * Opens the endpoint, reads the first message and closes the connection.
	 *
	 * @param uri the address of the endpoint
	 * @param customizer the change of the handshake, for example its headers
	 * @return Status and first message
	 * @throws Exception when the server does not answer
	 */
	private static Handshake open(final URI uri, final Consumer<WebSocket.Builder> customizer) throws Exception {
		try (final var client = newHttpClient()) {

			final var first = new CompletableFuture<String>();
			final var builder = client.newWebSocketBuilder();

			customizer.accept(builder);

			try {

				final var ws = builder
					.buildAsync(uri, new FirstMessage(first))
					.get(TIMEOUT, SECONDS);

				final var message = first.get(TIMEOUT, SECONDS);

				ws.abort();

				return new Handshake(SWITCHING_PROTOCOLS, message, NO_CHALLENGE);

			} catch (final ExecutionException e) {

				if (e.getCause() instanceof WebSocketHandshakeException rejected) {

					final var response = rejected.getResponse();
					final var status = response.statusCode();
					final var challenge = challengeOf(response);

					return new Handshake(status, NO_MESSAGE, challenge);
				}

				throw e;
			}
		}
	}

	/**
	 * Returns the header with which a server asks a browser for a login.
	 *
	 * @param response the response of the server
	 * @return Header {@code WWW-Authenticate}, null when the response does not have it
	 */
	public static String challengeOf(final HttpResponse<?> response) {
		return response
			.headers()
			.firstValue(CHALLENGE_HEADER)
			.orElse(NO_CHALLENGE);
	}

	/**
	 * Gets a page with the given headers.
	 *
	 * @param uri the address of the page
	 * @param headers the headers, for example {@code Authorization}
	 * @return The response
	 * @throws Exception when the server does not answer
	 */
	public static HttpResponse<String> get(final URI uri, final Map<String, String> headers) throws Exception {
		try (final var client = newHttpClient()) {

			final var builder = HttpRequest.newBuilder(uri);

			headers.forEach(builder::header);

			final var request = builder.build();

			return client.send(request, BodyHandlers.ofString());
		}
	}

	/**
	 * Opens the endpoint over a plain TCP socket and reads nothing after the handshake, like a page
	 * that a phone put to sleep.
	 *
	 * @return The open socket, the caller closes it
	 * @throws Exception when the connection fails
	 */
	public static Socket connect() throws Exception {

		final var port = WEB_SOCKET.getPort();
		final var socket = new Socket();

		// A small buffer fills up soon, so the test is short. It must be set before the connection.

		socket.setReceiveBufferSize(4096);
		socket.connect(new InetSocketAddress("localhost", port));

		final var host = "localhost:" + port;
		final var bytes = upgrade(host, null, null).getBytes(StandardCharsets.US_ASCII);
		final var output = socket.getOutputStream();

		output.write(bytes);
		output.flush();

		return socket;
	}

	/**
	 * Sends a handshake over a plain TCP socket and reads the status. The HTTP client of the JDK does
	 * not let a test set the {@code Host} header, which a browser sends after DNS rebinding.
	 *
	 * @param host the {@code Host} header, for example {@code evil.example.com:8081}
	 * @param origin the {@code Origin} header, null to send none, like a client outside a browser
	 * @return HTTP status of the answer
	 * @throws Exception when the connection fails
	 */
	public static int handshake(final String host, final String origin) throws Exception {
		return handshake(host, origin, null);
	}

	/**
	 * Sends a handshake like {@link #handshake(String, String)}, through a proxy that names the host
	 * of the page in {@code X-Forwarded-Host}.
	 *
	 * @param host the {@code Host} header, for example {@code 127.0.0.1:8081}
	 * @param origin the {@code Origin} header, null to send none
	 * @param forwardedHost the {@code X-Forwarded-Host} header, null to send none
	 * @return HTTP status of the answer
	 * @throws Exception when the connection fails
	 */
	public static int handshake(final String host, final String origin, final String forwardedHost) throws Exception {

		final var request = upgrade(host, origin, forwardedHost);

		return exchange(request);
	}

	/**
	 * Gets a page over a plain TCP socket, with any {@code Host} header, and reads only the status.
	 *
	 * @param uri the address of the page, only its path is used
	 * @param host the {@code Host} header, for example {@code evil.example.com:8081}
	 * @param authorization the {@code Authorization} header, null to send none
	 * @return HTTP status of the answer
	 * @throws Exception when the connection fails
	 */
	public static int getStatus(final URI uri, final String host, final String authorization) throws Exception {

		final var path = uri.getPath();
		final var authorizationLine = header("Authorization", authorization);
		final var request = """
			GET %s HTTP/1.1\r
			Host: %s\r
			%sConnection: close\r
			\r
			""".formatted(path, host, authorizationLine);

		return exchange(request);
	}

	/**
	 * Sends a raw request and reads the status of the answer.
	 *
	 * @param request the request with all its headers
	 * @return HTTP status of the answer
	 * @throws Exception when the connection fails
	 */
	private static int exchange(final String request) throws Exception {

		final var port = WEB_SOCKET.getPort();

		try (final var socket = new Socket("localhost", port)) {

			socket.setSoTimeout(READ_TIMEOUT);

			final var output = socket.getOutputStream();
			final var bytes = request.getBytes(StandardCharsets.US_ASCII);

			output.write(bytes);
			output.flush();

			final var input = socket.getInputStream();

			try (final var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.US_ASCII))) {

				final var line = reader.readLine();

				if (line == null) {
					throw new IllegalStateException("Server closed the connection without a status line");
				}

				final var status = line.split(" ");

				return Integer.parseInt(status[1]);
			}
		}
	}

	/**
	 * Makes the request that opens the endpoint.
	 */
	private static String upgrade(final String host, final String origin, final String forwardedHost) {

		final var originLine = header("Origin", origin);
		final var forwardedLine = header("X-Forwarded-Host", forwardedHost);

		return """
			GET /ws/device HTTP/1.1\r
			Host: %s\r
			%s%sUpgrade: websocket\r
			Connection: Upgrade\r
			Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r
			Sec-WebSocket-Version: 13\r
			\r
			""".formatted(host, originLine, forwardedLine);
	}

	/**
	 * Makes one header line of a raw request.
	 *
	 * @param name the header name
	 * @param value the header value, null for no header
	 * @return The line with its line end, empty for no header
	 */
	private static String header(final String name, final String value) {

		if (value == null) {
			return "";
		}

		return "%s: %s\r\n".formatted(name, value);
	}

	/**
	 * Makes the {@code Authorization} header of Basic login.
	 *
	 * @param user the user
	 * @param password the password
	 * @return Header value, for example {@code Basic Ym9iZWs6c2VjcmV0}
	 */
	public static String basic(final String user, final String password) {

		final var credentials = user + ":" + password;
		final var bytes = credentials.getBytes(StandardCharsets.UTF_8);
		final var encoded = BASE64.encodeToString(bytes);

		return "Basic " + encoded;
	}

	/**
	 * Listener that keeps the first whole text message. The client calls it for one message at a
	 * time, so the parts need no lock.
	 */
	private static final class FirstMessage implements WebSocket.Listener {

		/**
		 * Where the first message goes.
		 */
		private final CompletableFuture<String> first;

		/**
		 * Parts of the message received so far.
		 */
		private final StringBuilder parts = new StringBuilder();

		/**
		 * Creates the listener.
		 *
		 * @param first where the first message goes
		 */
		FirstMessage(final CompletableFuture<String> first) {
			this.first = first;
		}

		/**
		 * Adds a part of a text message, and completes the first message after its last part.
		 *
		 * @param ws the connection
		 * @param data the part of the message
		 * @param last true for the last part of the message
		 * @return Null, the part is processed at once
		 */
		@Override
		public CompletionStage<?> onText(final WebSocket ws, final CharSequence data, final boolean last) {

			parts.append(data);

			if (last) {
				first.complete(parts.toString());
			}

			ws.request(1);

			return null;
		}
	}
}
