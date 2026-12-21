package com.github.sarxos.ha.projection;

import java.util.List;

import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Gives the read-only view of all devices and their entities, with current values. Projections
 * (the WebSocket snapshot, the Lovelace card, the AsyncAPI document and the JSON-RPC methods of dev
 * mode) read the model here, so none of them maps the registry on its own.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class ModelView {

	@Inject
	DeviceRegistry registry;

	/**
	 * Returns views of all devices. Each call makes new views with the values of this moment.
	 *
	 * @return Device views in registration order
	 */
	public List<DeviceView> devices() {
		return registry
			.devices()
			.stream()
			.map(this::toView)
			.toList();
	}

	/**
	 * Makes the view of one device with the current states of its entities.
	 *
	 * @param device the device description
	 * @return View of the device
	 */
	private DeviceView toView(final DeviceDescriptor device) {

		final var states = registry.entities(device.id());

		return DeviceView.of(device, states);
	}
}
