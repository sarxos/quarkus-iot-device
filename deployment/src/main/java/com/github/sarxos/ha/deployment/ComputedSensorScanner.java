package com.github.sarxos.ha.deployment;

import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.List;

import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.deployment.utils.EntityItemUtils;


/**
 * Finds computed sensors - sensor methods without a period. It runs before the validation steps,
 * so it skips invalid methods silently. The validation steps report them and stop the build.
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
	 * @param index the index holding the annotation classes
	 * @param entities the entities of all devices
	 * @return One build item per computed sensor
	 */
	static List<ComputedSensorBuildItem> scan(final IndexView index, final List<EntityBuildItem> entities) {
		return entities
			.stream()
			.filter(EntityBuildItem::isMethod)
			.filter(EntityItemUtils::isSensorEntity)
			.filter(EntityItemUtils::isNoArgMethod)
			.filter(EntityItemUtils::isAccessible) // not private
			.filter(entity -> hasNoPeriod(index, entity))
			.map(ComputedSensorBuildItem::new)
			.toList();
	}

	private static boolean hasNoPeriod(final IndexView index, final EntityBuildItem entity) {

		final var annotation = entity.annotation();
		final var every = EntityAttributes
			.of(annotation, index)
			.every();

		return isBlank(every);
	}
}
