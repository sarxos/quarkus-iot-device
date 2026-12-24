package com.github.sarxos.ha.deployment;

import java.util.List;

import com.github.sarxos.ha.deployment.utils.EntityItemUtils;


/**
 * Finds sampling sensors - sensor methods with {@code @Sampling} that the framework can call. It
 * runs before the validation steps, so it skips invalid methods silently. The validation steps
 * report them and stop the build.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SamplingSensorScanner {

	private SamplingSensorScanner() {
		// Who scans the scanner? Nobody, it has no instances.
	}

	/**
	 * Finds the sensor methods of all devices that the framework can call.
	 *
	 * @param entities the entities of all devices
	 * @return One build item per callable sensor method
	 */
	static List<SamplingSensorBuildItem> scan(final List<EntityBuildItem> entities) {
		return entities
			.stream()
			.filter(EntityBuildItem::isMethod)
			.filter(EntityItemUtils::isReadOnlyEntity)
			.filter(EntityItemUtils::isNoArgMethod)
			.filter(EntityItemUtils::isAccessible) // not private
			.filter(SamplingSensorScanner::isSampling)
			.map(SamplingSensorBuildItem::new)
			.toList();
	}

	/**
	 * Tells whether the method has only {@code @Sampling}, with a positive period. A method with
	 * both policies is invalid, and the validation steps report it.
	 *
	 * @param entity the sensor method
	 * @return True when the framework samples the method
	 */
	private static boolean isSampling(final EntityBuildItem entity) {

		final var method = entity.method();
		final var hasPeriod = SensorPolicies
			.period(method)
			.isPresent();
		final var isComputing = SensorPolicies.isComputing(method);

		return hasPeriod && !isComputing;
	}
}
