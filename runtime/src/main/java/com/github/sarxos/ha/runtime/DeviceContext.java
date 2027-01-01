package com.github.sarxos.ha.runtime;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;


/**
 * Interface for {@link DeviceRegistry} operations that a {@link DeviceBehavior} can use on its
 * device. The {@link DeviceRegistry} calls the behavior under its lock, so these operations run
 * under the lock too, and the behavior does not see the lock.
 */
interface DeviceContext {

	/**
	 * Sets the value of an entity at once - parses, range checks and validates the whole device.
	 * Computed sensors are settled before the method returns, so the next order sees their new
	 * values.
	 *
	 * @param order the order
	 * @return Accepted, or rejected with a reason
	 */
	CommandResult execute(final SetValue order);

	/**
	 * Returns the entities that the framework reads from a source, for example from a probe, in the
	 * order in which they must be read. A sensor method can use a sampling entity, so the entities
	 * come first.
	 *
	 * @return Sampling entities of the device, and then its sampling sensor methods
	 */
	List<EntityState<?>> sensors();

	/**
	 * Checks whether ticks come, so a sensor without a value can be read again.
	 *
	 * @return True when ticks come
	 */
	boolean isTicking();

	/**
	 * Assigns values from before the restart, all together. Each value is parsed and range checked
	 * alone. The rules of the device are not checked, see {@link #findBrokenRules()}.
	 *
	 * @param values values in wire format by entity
	 * @return The reason why no value is assigned, empty when all of them are
	 */
	Optional<String> assign(final Map<EntityState<?>, String> values);

	/**
	 * Gives entities their earlier values back.
	 *
	 * @param values values by entity
	 */
	void revert(final Map<EntityState<?>, Object> values);

	/**
	 * Computes the nodes of this device that wait and that the behavior lets compute, see
	 * {@link DeviceBehavior#isComputing(EntityState)}. Nodes of the other devices stay as they are,
	 * because an observer of their changes can fail, and it must not stop the start of this device.
	 */
	void compute();

	/**
	 * Checks the rules of the device, for example its {@code @AssertTrue} methods, on the current
	 * values.
	 *
	 * @return Messages of the broken rules, empty when the device keeps all of them
	 */
	Optional<String> findBrokenRules();
}
