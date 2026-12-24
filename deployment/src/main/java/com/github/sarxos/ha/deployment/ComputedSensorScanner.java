package com.github.sarxos.ha.deployment;

import java.util.List;

import com.github.sarxos.ha.deployment.utils.EntityItemUtils;


/**
 * Finds computed sensors - sensor methods with {@code @Computing}. It runs before the validation
 * steps, so it skips invalid methods silently. The validation steps report them and stop the
 * build.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ComputedSensorScanner {

	private ComputedSensorScanner() {
		// Computes nothing, it only finds what others compute.
	}

	/**
	 * Finds the computed sensors of all devices.
	 *
	 * @param entities the entities of all devices
	 * @return One build item per computed sensor
	 */
	static List<ComputedSensorBuildItem> scan(final List<EntityBuildItem> entities) {
		return entities
			.stream()
			.filter(EntityBuildItem::isMethod)
			.filter(EntityItemUtils::isReadOnlyEntity)
			.filter(EntityItemUtils::isNoArgMethod)
			.filter(EntityItemUtils::isAccessible) // not private
			.filter(ComputedSensorScanner::isComputing)
			.map(ComputedSensorBuildItem::new)
			.toList();
	}

	/**
	 * Tells whether the method has only {@code @Computing}. A method with both policies is
	 * invalid, and the validation steps report it.
	 *
	 * @param entity the sensor method
	 * @return True when the framework computes the method
	 */
	private static boolean isComputing(final EntityBuildItem entity) {

		final var method = entity.method();
		final var isComputing = SensorPolicies.isComputing(method);
		final var isSampling = SensorPolicies.isSampling(method);

		return isComputing && !isSampling;
	}
}
