package com.github.sarxos.ha.dev;

import java.util.List;


/**
 * Data sent to the Dev UI card over JSON-RPC. Every message is a DTO.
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
	 * Device with its entities and their current values.
	 *
	 * @param id device identifier
	 * @param name human readable name
	 * @param manufacturer manufacturer, may be empty
	 * @param model model, may be empty
	 * @param beanClass name of the device class
	 * @param entities entities of the device
	 */
	public record DeviceDto(
		String id,
		String name,
		String manufacturer,
		String model,
		String beanClass,
		List<EntityDto> entities) {}

	/**
	 * Entity with its current value.
	 *
	 * @param id entity identifier
	 * @param name human readable name
	 * @param kind Home Assistant component, for example {@code switch}
	 * @param writable whether Home Assistant may change the value
	 * @param valueType simple name of the value type, for example {@code Double}
	 * @param unit unit of measurement, {@code null} when absent
	 * @param deviceClass Home Assistant device class, {@code null} when absent
	 * @param stateClass Home Assistant state class, {@code null} when absent
	 * @param min lowest accepted value of a number, {@code null} otherwise
	 * @param max highest accepted value of a number, {@code null} otherwise
	 * @param step step of a number, {@code null} otherwise
	 * @param every period of a sampling sensor method or a sampling entity, {@code null} for a field
	 *            the device sets and a computed sensor
	 * @param computed whether the framework calculates the value from other entities
	 * @param value current value, {@code null} when there is no value yet
	 * @param overridden whether the value is overridden
	 */
	public record EntityDto(
		String id,
		String name,
		String kind,
		boolean writable,
		String valueType,
		String unit,
		String deviceClass,
		String stateClass,
		Double min,
		Double max,
		Double step,
		String every,
		boolean computed,
		Object value,
		boolean overridden) {}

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
