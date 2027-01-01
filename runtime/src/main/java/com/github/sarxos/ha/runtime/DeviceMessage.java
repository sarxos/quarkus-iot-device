package com.github.sarxos.ha.runtime;

import java.time.Instant;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.Tick;


/**
 * A message to a device. The registry gives it to the current {@link DeviceBehavior} of the
 * device, under the registry lock, so messages of all devices take effect one after another.
 * <p>
 * A message is an order. Its name says what the device must do when it gets the message, for
 * example {@link SetValue}, and not what the message is. Events are different - they are facts
 * that already happened, so their names use the past tense and end with {@code Event}, for
 * example {@link DeviceReadyEvent}. {@link Tick} and {@link Changed} keep their names.
 * <p>
 * There are two kinds of messages:
 * <ul>
 * <li>{@link SetValue} - an order from a user or an automation. Such orders take effect in the
 * order they come. While the device is not ready, they are rejected.</li>
 * <li>{@link Directive} - an order that controls the device itself, for example
 * {@link RestoreValue}.</li>
 * </ul>
 */
sealed interface DeviceMessage {

	/**
	 * Set the value of an entity. An order from a user or an automation, for example a command
	 * from Home Assistant. Such orders take effect in the order they come.
	 *
	 * @param address entity address, its device may be {@code null} when the entity is unique
	 * @param raw value in wire format, for example {@code ON} or {@code 42.5}
	 * @param source transport identifier, becomes {@link Changed#source()}
	 */
	record SetValue(
		EntityAddress address,
		String raw,
		String source) implements DeviceMessage {}

	/**
	 * An order that controls the device itself, not an entity value from a user. A directive can
	 * come too late, for example a restored value after the restore - the behavior then ignores it.
	 */
	sealed interface Directive extends DeviceMessage {}

	/**
	 * Restore the value of an entity from before the restart, for example a value retained by
	 * the MQTT broker.
	 *
	 * @param state the entity
	 * @param raw value in wire format
	 */
	record RestoreValue(
		EntityState<?> state,
		String raw) implements Directive {}

	/**
	 * Start the device, when it awaits no value from before the restart. The device reads its
	 * sensors and gets ready, or it keeps trying, see {@link Initializing}.
	 */
	record StartDevice() implements Directive {}

	/**
	 * Read the sensors that have no value, and those that are due on the tick. Only a device that
	 * could not get ready yet needs it, for example because its probe is disconnected.
	 *
	 * @param tick the tick
	 */
	record ReadSensors(Tick tick) implements Directive {}

	/**
	 * End the restore, because the restore window is over. The device starts with the values it
	 * got so far.
	 *
	 * @param at time when the restore window ended
	 */
	record EndRestore(Instant at) implements Directive {}
}
