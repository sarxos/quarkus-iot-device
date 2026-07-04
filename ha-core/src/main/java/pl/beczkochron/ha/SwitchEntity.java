package pl.beczkochron.ha;

import java.util.Map;


/**
 * Switch with ON and OFF state, Home Assistant can toggle it.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class SwitchEntity extends Entity {

	private boolean on;

	public SwitchEntity(final String id, final String name) {
		super(id, name);
	}

	@Override
	public String component() {
		return "switch";
	}

	@Override
	public boolean isWritable() {
		return true;
	}

	@Override
	public String state() {
		return on ? "ON" : "OFF";
	}

	@Override
	public void command(final String value) {
		on = "ON".equalsIgnoreCase(value.trim());
	}

	public boolean isOn() {
		return on;
	}

	public void on(final boolean on) {
		this.on = on;
	}

	@Override
	public Map<String, Object> discovery(final String deviceId, final Map<String, Object> device, final String base) {

		final var payload = super.discovery(deviceId, device, base);

		payload.put("payload_on", "ON");
		payload.put("payload_off", "OFF");

		return payload;
	}
}
