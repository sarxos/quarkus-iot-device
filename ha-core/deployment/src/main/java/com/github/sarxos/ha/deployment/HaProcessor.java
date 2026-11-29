package com.github.sarxos.ha.deployment;

import static io.quarkus.core.Phase.STATIC_INIT;

import java.util.List;

import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.runtime.DeviceModel;

import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem.ValidationErrorBuildItem;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import jakarta.inject.Singleton;


/**
 * Build steps of the Home Assistant extension. Each step only describes one edge of the build graph
 * and delegates the work to a stateless helper.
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
	FeatureBuildItem doProvideFeatureName() {
		return new FeatureBuildItem(FEATURE);
	}

	/**
	 * Finds the device classes.
	 *
	 * @param combined the index of the application
	 * @return One build item per device class
	 */
	@BuildStep
	List<DeviceClassBuildItem> doFindDeviceClasses(final CombinedIndexBuildItem combined) {

		final var index = combined.getIndex();
		final var classes = DeviceClassScanner.scan(index);

		return classes;
	}

	/**
	 * Finds the entity fields of every device, including the fields of its superclasses.
	 *
	 * @param combined the index of the application
	 * @param devices the device classes
	 * @return One build item per entity of every device
	 */
	@BuildStep
	List<EntityBuildItem> doFindDeviceEntities(
		final CombinedIndexBuildItem combined,
		final List<DeviceClassBuildItem> devices) {

		final var index = combined.getIndex();
		final var entities = EntityScanner.scan(index, devices);

		return entities;
	}

	/**
	 * Finds the observers of the changes of single entities.
	 *
	 * @param combined the index of the application
	 * @return One build item per observer qualified with an entity
	 */
	@BuildStep
	List<EntityObserverBuildItem> doFindEntityObservers(final CombinedIndexBuildItem combined) {

		final var index = combined.getIndex();
		final var observers = ObserverScanner.scan(index);

		return observers;
	}

	/**
	 * Defines a static init service that creates {@link DeviceModel} from descriptors of all
	 * entities. Quarkus turns the lambda and the captured descriptors into bytecode, so the runtime
	 * never reads entity annotations.
	 * <p>
	 * It is a leaf of the build graph, but Quarkus still runs it. A step with
	 * {@link ServiceRegistrar} produces service metadata, which the bytecode generator consumes.
	 * <p>
	 * The {@link DeviceModel} synthetic bean is created in {@link #doCreateDeviceModelBean}.
	 *
	 * @param registrar the registrar of startup services
	 * @param combined the index of the application
	 * @param entities the entities of all devices
	 */
	@BuildStep
	void doRecordDeviceModelService(
		final ServiceRegistrar registrar,
		final CombinedIndexBuildItem combined,
		final List<EntityBuildItem> entities) {

		final var index = combined.getIndex();
		final var descriptors = EntityDescriptors.of(index, entities);

		registrar
			.forService(DeviceModel.class)
			.atPhase(STATIC_INIT)
			.onStart(context -> new DeviceModel(descriptors));
	}

	/**
	 * Declares {@link DeviceModel} as a synthetic singleton bean. The bean takes its instance from
	 * the service defined in {@link #doCreateDeviceModelService}. ArC looks the service value up by
	 * its type at runtime, on first use of the bean, so this step does not depend on the service
	 * step.
	 *
	 * @return Synthetic bean of the device model
	 */
	@BuildStep
	SyntheticBeanBuildItem doCreateDeviceModelSyntheticBean() {
		return SyntheticBeanBuildItem
			.configure(DeviceModel.class)
			.scope(Singleton.class)
			.serviceValue(DeviceModel.class)
			.unremovable()
			.done();
	}

	/**
	 * Registers Jackson DTOs for reflection, so Jackson can read and write them in a native image
	 * without a {@code reflect-config.json} file.
	 *
	 * @param combined the index of the application
	 * @return Reflection registration of the DTO classes
	 */
	@BuildStep
	ReflectiveClassBuildItem doRegisterReflectiveClasses(final CombinedIndexBuildItem combined) {

		final var index = combined.getIndex();
		final var dtos = ReflectiveClassScanner.scan(index);

		return ReflectiveClassBuildItem
			.builder(dtos)
			.constructors()
			.methods()
			.fields()
			.reason("Jackson reads and writes DTOs with reflection")
			.build();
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
	List<ValidationErrorBuildItem> doValidateEntityDeclarations(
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
	List<ValidationErrorBuildItem> doValidateEntityOwners(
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
	List<ValidationErrorBuildItem> doValidateEntityObservers(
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
