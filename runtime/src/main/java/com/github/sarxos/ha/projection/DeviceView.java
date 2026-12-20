package com.github.sarxos.ha.projection;

import java.util.List;

import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.EntityState;


/**
 * Read-only view of one device with views of its entities. Like {@link EntityView}, the JSON names
 * are the component names, and JavaScript of the Dev UI card and the service panel reads them.
 *
 * @author Bartosz Firyn (sarxos)
 * @param id device identifier
 * @param name human readable name
 * @param manufacturer manufacturer, may be empty
 * @param model model, may be empty
 * @param beanClass name of the device class
 * @param entities views of the device entities, in registration order
 */
public record DeviceView(
	String id,
	String name,
	String manufacturer,
	String model,
	String beanClass,
	List<EntityView> entities) {

	/**
	 * Makes the view of a device from its description and the states of its entities.
	 *
	 * @param device the device description
	 * @param states the states of the device entities
	 * @return View of the device
	 */
	public static DeviceView of(final DeviceDescriptor device, final List<EntityState<?>> states) {

		final var entities = states
			.stream()
			.map(EntityView::of)
			.toList();
		final var id = device.id();
		final var name = device.name();
		final var manufacturer = device.manufacturer();
		final var model = device.model();
		final var beanClass = device
			.beanClass()
			.getName();

		return new DeviceView(id, name, manufacturer, model, beanClass, entities);
	}
}
