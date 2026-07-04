package pl.beczkochron.ha;

import java.util.Map;


/**
 * Number set from Home Assistant, for example a threshold.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class NumberEntity extends Entity {

	private final double min;
	private final double max;
	private final String unit;
	private double value;

	public NumberEntity(final String id, final String name, final double min, final double max, final String unit) {
		super(id, name);
		this.min = min;
		this.max = max;
		this.unit = unit;
		this.value = min;
	}

	@Override
	public String component() {
		return "number";
	}

	@Override
	public boolean isWritable() {
		return true;
	}

	@Override
	public String state() {
		return String.valueOf(value);
	}

	@Override
	public void command(final String value) {
		try {
			value(Double.parseDouble(value.trim()));
		} catch (final NumberFormatException e) {
			// ignore garbage from HA
		}
	}

	public double value() {
		return value;
	}

	public void value(final double value) {
		this.value = Math.clamp(value, min, max);
	}

	@Override
	public Map<String, Object> discovery(final String deviceId, final Map<String, Object> device, final String base) {

		final var payload = super.discovery(deviceId, device, base);

		payload.put("min", min);
		payload.put("max", max);
		payload.put("step", 1);
		payload.put("mode", "box");

		if (unit != null) {
			payload.put("unit_of_measurement", unit);
		}

		return payload;
	}
}
