package com.github.sarxos.ha.deployment;

import java.util.List;

import com.github.sarxos.ha.deployment.errors.ModelException;

import io.quarkus.arc.deployment.ValidationPhaseBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem.ValidationErrorBuildItem;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;


/**
 * Build steps of the Home Assistant extension. Each step only describes one edge of the build
 * graph and delegates the work to a stateless helper.
 * <p>
 * Validation steps take {@link ValidationPhaseBuildItem} only to run in the validation phase of
 * ArC. Every problem becomes its own {@link ValidationErrorBuildItem}, so one build reports all
 * problems of the model at once.
 *
 * @author Bartosz Firyn (sarxos)
 */
class HaProcessor {

	private static final String FEATURE = "home-assistant";

	/**
	 * Adds the extension to the installed features listed at startup.
	 *
	 * @return Feature of the extension
	 */
	@BuildStep
	FeatureBuildItem feature() {
		return new FeatureBuildItem(FEATURE);
	}

	/**
	 * Finds the device classes.
	 *
	 * @param combined the index of the application
	 * @return One build item per device class
	 */
	@BuildStep
	List<DeviceBuildItem> devices(final CombinedIndexBuildItem combined) {

		final var index = combined.getIndex();

		return DeviceScanner.scan(index);
	}

	/**
	 * Finds the entity fields of every device, including the fields of its superclasses.
	 *
	 * @param combined the index of the application
	 * @param devices the device classes
	 * @return One build item per entity of every device
	 */
	@BuildStep
	List<EntityBuildItem> entities(final CombinedIndexBuildItem combined, final List<DeviceBuildItem> devices) {

		final var index = combined.getIndex();

		return EntityScanner.scan(index, devices);
	}

	/**
	 * Finds the observers of the changes of single entities.
	 *
	 * @param combined the index of the application
	 * @return One build item per observer qualified with an entity
	 */
	@BuildStep
	List<EntityObserverBuildItem> observers(final CombinedIndexBuildItem combined) {

		final var index = combined.getIndex();
		final var observers = ObserverScanner.scan(index);

		return observers;
	}

	/**
	 * Checks the declarations of entities.
	 *
	 * @param phase the validation phase of ArC, taken only to run in that phase
	 * @param combined the index of the application
	 * @param entities the entities of all devices
	 * @return One error per problem found
	 */
	@BuildStep
	List<ValidationErrorBuildItem> validateEntities(
		final ValidationPhaseBuildItem phase,
		final CombinedIndexBuildItem combined,
		final List<EntityBuildItem> entities) {

		final var index = combined.getIndex();
		final var problems = EntityRules.check(index, entities);

		return errors(problems);
	}

	/**
	 * Checks that every entity field belongs to a device.
	 *
	 * @param phase the validation phase of ArC, taken only to run in that phase
	 * @param combined the index of the application
	 * @param entities the entities of all devices
	 * @return One error per problem found
	 */
	@BuildStep
	List<ValidationErrorBuildItem> validateDevices(
		final ValidationPhaseBuildItem phase,
		final CombinedIndexBuildItem combined,
		final List<EntityBuildItem> entities) {

		final var index = combined.getIndex();
		final var problems = DeviceRules.check(index, entities);

		return errors(problems);
	}

	/**
	 * Checks that every observer qualified with an entity can be called.
	 *
	 * @param phase the validation phase of ArC, taken only to run in that phase
	 * @param observers the observers qualified with an entity
	 * @param entities the entities of all devices
	 * @return One error per problem found
	 */
	@BuildStep
	List<ValidationErrorBuildItem> validateObservers(
		final ValidationPhaseBuildItem phase,
		final List<EntityObserverBuildItem> observers,
		final List<EntityBuildItem> entities) {

		final var problems = ObserverRules.check(observers, entities);

		return errors(problems);
	}

	private static List<ValidationErrorBuildItem> errors(final List<ModelException> problems) {
		return problems
			.stream()
			.map(ValidationErrorBuildItem::new)
			.toList();
	}
}
