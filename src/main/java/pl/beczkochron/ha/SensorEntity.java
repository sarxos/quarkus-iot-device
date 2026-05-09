package pl.beczkochron.ha;

import java.util.Map;


/**
 * Read only sensor, for example liquid level.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class SensorEntity extends Entity {

	private final String unit;
	private double value;

	public SensorEntity(final String id, final String name, final String unit) {
		super(id, name);
		this.unit = unit;
	}

	@Override
	public String component() {
		return "sensor";
	}

	@Override
	public String state() {
		return String.valueOf(value);
	}

	public double value() {
		return value;
	}

	public void value(final double value) {
		this.value = value;
	}

	@Override
	public Map<String, Object> discovery(final String deviceId, final Map<String, Object> device, final String base) {

		final var payload = super.discovery(deviceId, device, base);

		if (unit != null) {
			payload.put("unit_of_measurement", unit);
		}

		return payload;
	}
}
