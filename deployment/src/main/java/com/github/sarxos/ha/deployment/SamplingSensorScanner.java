package com.github.sarxos.ha.deployment;

import java.lang.reflect.Modifier;
import java.util.List;

import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.deployment.utils.EntityItemUtils;


/**
 * Finds sensor methods that the framework can call. It runs before the validation steps, so it
 * skips invalid methods silently. The validation steps report them and stop the build.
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
	 * @param index the index holding the annotation classes
	 * @param entities the entities of all devices
	 * @return One build item per callable sensor method
	 */
	static List<SamplingSensorBuildItem> scan(final IndexView index, final List<EntityBuildItem> entities) {
		return entities
			.stream()
			.filter(EntityBuildItem::isMethod)
			.filter(EntityItemUtils::isSensorEntity)
			.filter(SamplingSensorScanner::isNoArgMethod)
			.filter(SamplingSensorScanner::isAccessible) // not private
			.filter(entity -> hasPeriod(index, entity))
			.map(SamplingSensorBuildItem::new)
			.toList();
	}

	/**
	 * Tells whether the method has no parameters. The generated invoker calls it without
	 * arguments.
	 *
	 * @param entity the method entity
	 * @return True when the method has no parameters
	 */
	private static boolean isNoArgMethod(final EntityBuildItem entity) {

		final var method = entity.method();
		final var parameters = method.parametersCount();

		return parameters == 0;
	}

	/**
	 * Tells whether the method is not private. ArC refuses to create an invoker for a private
	 * method.
	 *
	 * @param entity the method entity
	 * @return True when the method is not private
	 */
	private static boolean isAccessible(final EntityBuildItem entity) {

		final var method = entity.method();
		final var flags = method.flags();
		final var hidden = Modifier.isPrivate(flags);

		return !hidden;
	}

	private static boolean hasPeriod(final IndexView index, final EntityBuildItem entity) {

		final var annotation = entity.annotation();
		final var every = EntityAttributes
			.of(annotation, index)
			.every();

		return SamplingPeriods
			.parse(every)
			.isPresent();
	}
}
