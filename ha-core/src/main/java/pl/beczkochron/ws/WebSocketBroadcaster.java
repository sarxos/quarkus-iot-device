package pl.beczkochron.ws;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.websockets.next.OpenConnections;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Sends entity states to all web UI clients.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class WebSocketBroadcaster {

	@Inject
	OpenConnections connections;

	@Inject
	ObjectMapper mapper;

	public void broadcast(final StateMessage message) {

		final String json;
		try {
			json = mapper.writeValueAsString(message);
		} catch (final JsonProcessingException e) {
			throw new IllegalStateException(e);
		}

		connections.forEach(c -> c.sendText(json).subscribe().with(ok -> {}, e -> {}));
	}
}
