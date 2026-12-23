package com.github.sarxos.ha.api;

/**
 * Thrown when code calls a sensor method, and the sensor has no value yet. A sensor method returns
 * the value of its entity, and the entity gets a value only when the framework samples or computes
 * the sensor for the first time. A method with a primitive return type cannot return
 * {@code null}, so the call throws this exception instead.
 * <p>
 * A computed sensor that calls such a method fails, keeps its old value, and is computed again
 * when the called sensor gets a value.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class StateUnavailableException extends IllegalStateException {

	private final EntityAddress address;

	/**
	 * Creates the exception.
	 *
	 * @param address the address of the entity without a value
	 */
	public StateUnavailableException(final EntityAddress address) {
		super("""
			Sensor %s has no value yet. The framework has not sampled or computed \
			the sensor so far.""".formatted(address));
		this.address = address;
	}

	/**
	 * Returns the address of the entity without a value.
	 *
	 * @return Address of the entity
	 */
	public EntityAddress address() {
		return address;
	}
}
