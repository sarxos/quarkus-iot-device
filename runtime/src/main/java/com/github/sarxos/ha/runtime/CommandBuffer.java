package com.github.sarxos.ha.runtime;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Queue;

import com.github.sarxos.ha.api.EntityAddress;

import io.quarkus.logging.Log;


/**
 * Commands of one device that wait until the device can take them. An implementation of the
 * command pattern with a queue - each command is kept as an object, and {@link #flush()} gives the
 * commands to {@link DeviceRegistry} in the order they came, as if they came now.
 * <p>
 * For example, after a restart the device waits for its values retained by the broker. A command
 * that came before these values are restored would be checked against the initial values, and
 * the restore would then overwrite it. So the commands wait, and take effect after the restore,
 * each in its own transaction, on top of the restored values.
 * <p>
 * Create the buffer with {@link DeviceRegistry#bufferCommands(String, java.time.Duration)}. Close
 * it when the device is ready, best with try-with-resources. When nobody closes the buffer, the
 * registry flushes it at the deadline, so the commands never wait without end.
 * <p>
 * Thread safe. Commands come from the transports on their threads, and the flush can run on the
 * thread of the restore or on the tick thread.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class CommandBuffer implements AutoCloseable {

	private final DeviceRegistry registry;
	private final String deviceId;
	private final Instant deadline;

	/**
	 * Commands in the order they came. Accessed only while holding the monitor of this buffer.
	 */
	private final Queue<Command> commands = new ArrayDeque<>();

	/**
	 * True after the flush took the last command. Then new commands do not wait, they take effect
	 * at once. Accessed only while holding the monitor of this buffer.
	 */
	private boolean closed;

	/**
	 * True while a flush runs. A second flush at the same time, for example at the deadline,
	 * returns at once, so the commands still take effect in the order they came. Accessed only
	 * while holding the monitor of this buffer.
	 */
	private boolean flushing;

	/**
	 * Creates a buffer. Use {@link DeviceRegistry#bufferCommands(String, java.time.Duration)}.
	 *
	 * @param registry the registry that takes the commands at the flush
	 * @param deviceId identifier of the device whose commands wait
	 * @param deadline when the registry flushes the buffer, if nobody closed it before
	 */
	CommandBuffer(final DeviceRegistry registry, final String deviceId, final Instant deadline) {
		this.registry = registry;
		this.deviceId = deviceId;
		this.deadline = deadline;
	}

	/**
	 * Gives all waiting commands to the registry, one by one, in the order they came. Each command
	 * runs in its own transaction, unless the flush itself runs inside a transaction, for example
	 * on a tick. A command that comes during the flush goes to the end of the queue, and this flush
	 * takes it too. When the queue is empty, the buffer closes, and later commands take effect at
	 * once.
	 * <p>
	 * The monitor of the buffer is not held while a command runs. A command takes the registry
	 * lock, and a tick holds the registry lock when it flushes a buffer at its deadline. Holding
	 * both in different order on two threads would block both threads.
	 * <p>
	 * A command that fails with an exception, for example because a validation method of the
	 * device throws, is logged, and the next commands still take effect. The same applies to a
	 * stack overflow, for example from a loop of computed sensors through another bean - the stack
	 * is already unwound when it is caught. Otherwise the flush would stop before the buffer
	 * closes, and the commands of the device would wait for ever. When another error stops the
	 * flush, the buffer stays open with the rest of the commands, and the next flush, at the
	 * latest at the deadline, continues with them.
	 */
	public void flush() {

		synchronized (this) {

			if (closed || flushing) {
				return;
			}

			flushing = true;
		}

		try {
			while (true) {

				final var command = next();

				if (command == null) {
					break;
				}

				final var address = command.address();
				final var raw = command.raw();
				final var source = command.source();

				try {
					registry.execute(address, raw, source);
				} catch (final RuntimeException | StackOverflowError e) {
					Log.errorf(e, "Command %s=%s from %s failed after it waited in the buffer",
						address, raw, source);
				}
			}
		} finally {
			stopFlushing();
		}
	}

	/**
	 * Flushes the buffer, see {@link #flush()}.
	 */
	@Override
	public void close() {
		flush();
	}

	/**
	 * Returns the identifier of the device whose commands wait.
	 *
	 * @return Device identifier
	 */
	public String deviceId() {
		return deviceId;
	}

	/**
	 * Adds a command to the end of the queue.
	 *
	 * @param address entity address
	 * @param raw value in wire format
	 * @param source transport identifier
	 * @return True when the command waits, false when the buffer is closed and the caller must
	 *         run the command at once
	 */
	synchronized boolean offer(final EntityAddress address, final String raw, final String source) {

		if (closed) {
			return false;
		}

		return commands.add(new Command(address, raw, source));
	}

	/**
	 * Tells whether the deadline has passed.
	 *
	 * @param now the current time
	 * @return True when the registry must flush the buffer now
	 */
	boolean isExpired(final Instant now) {
		return !now.isBefore(deadline);
	}

	/**
	 * Takes the next command. When there is none, closes the buffer and removes it from the
	 * registry. The previous command has already finished at this point, so a command that comes
	 * after the close and takes effect at once cannot pass a command from the queue.
	 *
	 * @return The next command, or null when the queue is empty
	 */
	private synchronized Command next() {

		final var command = commands.poll();

		if (command == null) {
			closed = true;
			registry.removeBuffer(this);
		}

		return command;
	}

	/**
	 * Ends a flush, also one that an error stopped, so the next flush can run.
	 */
	private synchronized void stopFlushing() {
		flushing = false;
	}

	/**
	 * A command that waits in the buffer.
	 *
	 * @param address entity address
	 * @param raw value in wire format
	 * @param source transport identifier
	 */
	private record Command(
		EntityAddress address,
		String raw,
		String source) {}
}
