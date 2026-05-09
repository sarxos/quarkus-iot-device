package pl.beczkochron.ha;

import java.util.LinkedHashMap;
import java.util.Map;


/**
 * Base of a Home Assistant entity published over MQTT discovery.
 *
 * @author Bartosz Firyn (sarxos)
 */
public abstract class Entity {

	private final String id;
	private final String name;

	protected Entity(final String id, final String name) {
		this.id = id;
		this.name = name;
	}

	public String id() {
		return id;
	}

	public String name() {
		return name;
	}

	/**
	 * @return Home Assistant component, for example sensor or switch
	 */
	public abstract String component();

	/**
	 * @return The state as sent to Home Assistant
	 */
	public abstract String state();

	/**
	 * Applies the value received from Home Assistant.
	 *
	 * @param value the payload from the command topic
	 */
	public void command(final String value) {
		// read only by default
	}

	public boolean isWritable() {
		return false;
	}

	public String stateTopic(final String base) {
		return base + "/" + id + "/state";
	}

	public String commandTopic(final String base) {
		return base + "/" + id + "/set";
	}

	/**
	 * Builds the discovery payload. Subclasses add their own keys.
	 *
	 * @param deviceId the device id
	 * @param device the device block
	 * @param base the base topic
	 * @return Discovery payload
	 */
	public Map<String, Object> discovery(final String deviceId, final Map<String, Object> device, final String base) {

		final var payload = new LinkedHashMap<String, Object>();

		payload.put("name", name);
		payload.put("unique_id", deviceId + "_" + id);
		payload.put("device", device);
		payload.put("state_topic", stateTopic(base));

		if (isWritable()) {
			payload.put("command_topic", commandTopic(base));
		}

		return payload;
	}
}
