package com.github.sarxos.ha.mqtt;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.reactive.messaging.Message;

import io.smallrye.mutiny.Multi;
import io.smallrye.reactive.messaging.SubscriberDecorator;
import io.vertx.core.Context;
import io.vertx.core.Vertx;
import jakarta.inject.Singleton;


/**
 * Moves the messages of the {@code ha-out} channel to the thread of the MQTT connection, just
 * before the connector sends them.
 * <p>
 * Without it, a message is sent on the thread that published it, for example the thread of a
 * tick. The connector sends the message first, and only then remembers that it waits for the
 * confirmation of the broker. The confirmation comes on the thread of the connection. When it
 * comes before the connector remembers the message, it is lost, and the connector waits for it
 * forever. The connector sends one message at a time, so nothing is published after that. The
 * devices still work, but Home Assistant has their old states, until the application restarts. On
 * the thread of the connection this cannot happen, because this thread reads the confirmation only
 * after it has finished sending.
 * <p>
 * This is a workaround for a bug in SmallRye Reactive Messaging, which is not fixed yet (5.0.0
 * still has the bug). When a new version with the fix is out, check it, and simplify this code by
 * removing this class. Nothing else uses it.
 *
 * @see <a href="https://github.com/smallrye/smallrye-reactive-messaging/issues/3647">SmallRye
 *      issue 3647</a>
 */
@Singleton
class ConnectionThreadDecorator implements SubscriberDecorator {

	/**
	 * Runs commands on the thread of the MQTT connection.
	 * <p>
	 * The connector does not say which thread it is, but it asks for the next message on it, when
	 * the connection is ready or when the previous message is confirmed. So this is the thread
	 * that asked last. A command that comes before the first request waits for it. A connector
	 * without Vert.x, for example the one for tests, asks on a thread without a Vert.x context.
	 * Then the commands run at once, on the thread that calls.
	 */
	private static final class ConnectionThread implements Executor {

		/**
		 * Completed when the connector asks for the first message.
		 */
		private final CompletableFuture<Void> requested = new CompletableFuture<>();

		/**
		 * Vert.x context of the last request, or null when the connector does not use Vert.x.
		 */
		private volatile Context context;

		/**
		 * Remembers the current thread as the thread of the connection. Called when the connector
		 * asks for a message.
		 */
		void remember() {
			context = Vertx.currentContext();
			requested.complete(null);
		}

		/**
		 * Runs a command on the thread of the connection.
		 *
		 * @param command the command
		 */
		@Override
		public void execute(final Runnable command) {
			requested.thenRun(() -> run(command));
		}

		private void run(final Runnable command) {

			final var connection = context;

			if (connection == null) {
				command.run();
			} else {
				connection.runOnContext(_ -> command.run());
			}
		}
	}

	private static final String CHANNEL = "ha-out";

	/**
	 * Messages taken from the emitter in advance. The emitter has its own buffer.
	 */
	private static final int PREFETCH = 1;

	/**
	 * Moves the messages of the {@code ha-out} channel to the thread of the connection. Other
	 * channels belong to the application and stay as they are.
	 *
	 * @param messages the messages on the way to the connector
	 * @param channels names of the channel
	 * @param config configuration of the channel
	 * @return Messages for the connector
	 */
	@Override
	public Multi<? extends Message<?>> decorate(
		final Multi<? extends Message<?>> messages,
		final List<String> channels,
		final Config config) {

		if (!channels.contains(CHANNEL)) {
			return messages;
		}

		final var thread = new ConnectionThread();

		return messages
			.emitOn(thread, PREFETCH)
			.onRequest()
			.invoke(thread::remember);
	}
}
