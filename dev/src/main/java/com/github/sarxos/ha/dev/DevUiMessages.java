package com.github.sarxos.ha.dev;

import com.github.sarxos.ha.projection.DeviceView;
import com.github.sarxos.ha.projection.EntityView;


/**
 * Data sent to the Dev UI card over JSON-RPC. Every message is a DTO. Devices and entities go as
 * {@link DeviceView} and {@link EntityView}, the views that all projections share.
 * <p>
 * The JSON names are the names of the record components. The Dev UI serializer does not read
 * {@code @JsonProperty}, so a rename of a component also renames the JSON field. Then change the
 * card ({@code qwc-ha-devices.js}) too. The serializer leaves out fields with {@code null}.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class DevUiMessages {

	private DevUiMessages() {
		// No new instance, dude.
	}

	// NEVER CHANGE THE RECORD MEMBER NAMES, AND IF YOU DO, MAKE SURE TO UPDATE JAVASCRIPT

	/**
	 * Result of a command sent from the card.
	 *
	 * @param accepted whether the command was not rejected - it took effect, or it waits
	 * @param queued whether the command waits until the device is ready, for example until its
	 *        values are restored after a restart. It takes effect later, or it is rejected later
	 *        with a warning in the log.
	 * @param reason why the command was rejected, {@code null} when accepted
	 */
	public record CommandResultDto(
		boolean accepted,
		boolean queued,
		String reason) {}

	/**
	 * Change of an entity value.
	 *
	 * @param device device identifier
	 * @param entity entity identifier
	 * @param value new value, {@code null} when the value is gone
	 * @param overridden whether the value is overridden
	 * @param source who caused the change
	 */
	public record ChangeDto(
		String device,
		String entity,
		Object value,
		boolean overridden,
		String source) {}
}
