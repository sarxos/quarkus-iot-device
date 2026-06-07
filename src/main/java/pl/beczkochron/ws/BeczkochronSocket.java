package pl.beczkochron.ws;

import java.util.List;

import pl.beczkochron.BeczkochronRunner;

import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import jakarta.inject.Inject;


/**
 * Web UI endpoint. A new client gets all states at once, then updates from the broadcaster.
 *
 * @author Bartosz Firyn (sarxos)
 */
@WebSocket(path = "/ws")
public class BeczkochronSocket {

	@Inject
	BeczkochronRunner runner;

	@OnOpen
	List<StateMessage> onOpen() {
		return runner.snapshot();
	}

	@OnTextMessage
	void onCommand(final CommandMessage command) {
		runner.command(command.entity(), command.value());
	}
}
