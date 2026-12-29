package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.HA_DEVICE;
import static com.github.sarxos.ha.deployment.utils.ReflectionUtils.toClassLoadedByName;
import static com.github.sarxos.ha.deployment.utils.StreamUtils.concat;
import static io.quarkus.core.Phase.STATIC_INIT;
import static java.util.stream.Collectors.toSet;

import java.util.List;

import com.github.sarxos.ha.api.Persistent;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.utils.ReflectionUtils;
import com.github.sarxos.ha.runtime.DeviceMethods;
import com.github.sarxos.ha.runtime.DeviceModel;
import com.github.sarxos.ha.runtime.ModelConfig;
import com.github.sarxos.ha.runtime.SamplingEntities;

import io.quarkus.arc.deployment.AnnotationsTransformerBuildItem;
import io.quarkus.arc.deployment.AutoAddScopeBuildItem;
import io.quarkus.arc.deployment.BeanArchiveIndexBuildItem;
import io.quarkus.arc.deployment.BeanDiscoveryFinishedBuildItem;
import io.quarkus.arc.deployment.InvokerFactoryBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.deployment.UnremovableBeanBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem.ValidationErrorBuildItem;
import io.quarkus.arc.processor.BuiltinScope;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.GeneratedClassGizmo2Adaptor;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.GeneratedClassBuildItem;
import io.quarkus.deployment.builditem.GeneratedResourceBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveHierarchyBuildItem;
import jakarta.inject.Singleton;


/**
 * Build steps of the Home Assistant extension. Each step only describes one edge of the build graph
 * and delegates the work to a stateless helper.
 * <p>
 * Validation steps take {@link ValidationPhaseBuildItem} only to run in the validation phase of
 * ArC. Every problem becomes its own {@link ValidationErrorBuildItem}, so one build reports all
 * problems of the model at once.
 */
class HaProcessor {

	/**
	 * Name of the feature, listed at startup with the installed features.
	 */
	private static final String FEATURE = "home-assistant";

	/**
	 * Why the source types of sampling entities are registered for reflection.
	 */
	private static final String SOURCE_REASON = "The framework loads sources of sampling entities by name at start";

	/**
	 * Why the device classes with sampling entities are registered for reflection.
	 */
	private static final String DEVICE_REASON = "The framework loads devices with sampling entities by name at start";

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
	 * Makes every device class a singleton bean when it declares no scope. ArC then always knows
	 * the device bean, which the invokers of sensor methods need.
	 *
	 * @return Default scope of device classes
	 */
	@BuildStep
	AutoAddScopeBuildItem doAddSingletonScopeToDevice() {
		return AutoAddScopeBuildItem
			.builder()
			.isAnnotatedWith(HA_DEVICE)
			.defaultScope(BuiltinScope.SINGLETON)
			.reason("Device class without a scope")
			.build();
	}

	/**
	 * Makes every device class an eager bean, so the container creates it at start. The entities of
	 * a device exist only after the device is created, and the validation and the discovery at
	 * start need all of them.
	 *
	 * @return Transformation of device classes
	 */
	@BuildStep
	AnnotationsTransformerBuildItem doAddEagerToDevice() {

		final var transformation = DeviceEagerTransformation.create();

		return new AnnotationsTransformerBuildItem(transformation);
	}

	/**
	 * Hides entity annotations of entity methods from ArC, so ArC does not take sensor methods for
	 * producer methods.
	 *
	 * @return Transformation of entity methods
	 */
	@BuildStep
	AnnotationsTransformerBuildItem doHideEntityMethodsFromArc() {

		final var transformation = EntityMethodTransformation.create();

		return new AnnotationsTransformerBuildItem(transformation);
	}

	/**
	 * Keeps device beans that nothing injects. ArC removes unused beans, but the framework looks
	 * devices up by class at runtime, and sensor methods are called on the device bean.
	 *
	 * @return Unremovable device beans
	 */
	@BuildStep
	UnremovableBeanBuildItem doRegisterUnremovableDevices() {
		return UnremovableBeanBuildItem.beanClassAnnotation(HA_DEVICE);
	}

	/**
	 * Finds the entities of every device - fields of the device class and its superclasses, and
	 * methods of these classes and of the interfaces they implement (mixins).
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
	 * The {@link DeviceModel} synthetic bean is created in
	 * {@link #doCreateDeviceModelSyntheticBean}.
	 *
	 * @param registrar the registrar of startup services
	 * @param combined the index of the application
	 * @param entities the entities of all devices, the states of the reducers among them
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
			.onStart(_ -> new DeviceModel(descriptors));
	}

	/**
	 * Declares {@link DeviceModel} as a synthetic singleton bean. The bean takes its instance from
	 * the service defined in {@link #doRecordDeviceModelService}. ArC looks the service value up by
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
	 * Finds the valid reducers. The state of a reducer is an entity, so the entity scanner already
	 * found the reducer methods. Invalid reducers are skipped here and reported by
	 * {@link #doValidateReducers}.
	 *
	 * @param combined the index of the application
	 * @param entities the entities of all devices, the states of the reducers among them
	 * @return One build item per valid reducer, at most one per device
	 */
	@BuildStep
	List<ReducerBuildItem> doFindReducers(
		final CombinedIndexBuildItem combined,
		final List<EntityBuildItem> entities) {

		final var index = combined.getIndex();

		return ReducerRules.valid(index, entities);
	}

	/**
	 * Registers the states of the reducers for reflection, together with the types of their
	 * components. A native image can then create the states at runtime, write them as JSON and read
	 * them back after a restart.
	 *
	 * @param reducers the valid reducers of all devices
	 * @return The reflective classes, empty without reducers
	 */
	@BuildStep
	List<ReflectiveHierarchyBuildItem> doRegisterReducerStatesForReflection(final List<ReducerBuildItem> reducers) {
		return reducers
			.stream()
			.map(ReducerBuildItem::stateNames)
			.flatMap(List::stream)
			.distinct()
			.map(ReflectionUtils::toReflectiveReducerStateBuildItem)
			.toList();
	}

	/**
	 * Generates the event type {@code Changed<V>} of each value type of the entities, so an
	 * observer of {@code Changed<Heater>} gets the changes of a reducer state of type
	 * {@code Heater}, and an observer of {@code Changed<Double>} gets the changes of a numeric.
	 * The literals are application classes, and their constructors are registered for reflection,
	 * because the runtime creates them by name.
	 *
	 * @param entities the entities of all devices, the states of the reducers among them
	 * @param classes the producer of the generated classes
	 * @param resources the producer of the generated resources, which Gizmo needs
	 * @param reflection the producer of the reflective classes
	 */
	@BuildStep
	void doGenerateChangeLiterals(
		final List<EntityBuildItem> entities,
		final BuildProducer<GeneratedClassBuildItem> classes,
		final BuildProducer<GeneratedResourceBuildItem> resources,
		final BuildProducer<ReflectiveClassBuildItem> reflection) {

		final var valueTypes = entities
			.stream()
			.map(EntityDescriptors::valueTypeName)
			.distinct()
			.toList();

		if (valueTypes.isEmpty()) {
			return;
		}

		final var output = new GeneratedClassGizmo2Adaptor(classes, resources, true);
		final var literals = ChangeLiteralGenerator.generate(output, valueTypes);

		final var item = ReflectiveClassBuildItem
			.builder(literals.toArray(String[]::new))
			.constructors()
			.reason("The framework creates the event types of entity changes at start")
			.build();

		reflection.produce(item);
	}

	/**
	 * Finds the sensor methods the framework can call. Invalid methods are skipped here and
	 * reported by the validation steps.
	 *
	 * @param entities the entities of all devices
	 * @return One build item per callable sensor method
	 */
	@BuildStep
	List<SamplingSensorBuildItem> doFindSamplingSensors(final List<EntityBuildItem> entities) {
		return SamplingSensorScanner.scan(entities);
	}

	/**
	 * Finds the computed sensors, the sensor methods with {@code @Computing}. Invalid methods are
	 * skipped here and reported by the validation steps.
	 *
	 * @param entities the entities of all devices
	 * @return One build item per computed sensor
	 */
	@BuildStep
	List<ComputedSensorBuildItem> doFindComputedSensors(final List<EntityBuildItem> entities) {
		return ComputedSensorScanner.scan(entities);
	}

	/**
	 * Declares {@link DeviceMethods} as a synthetic singleton bean with one invoker per device
	 * method the framework calls: the sampling sensors, the computed sensors and the valid
	 * reducers. The invokers can be created only after ArC finds all beans, and the synthetic bean
	 * is still registered in time, because ArC adds synthetic beans after that point.
	 *
	 * @param factory the factory of invokers
	 * @param discovery all beans found by ArC
	 * @param beanIndex the index ArC works with
	 * @param sampling the sampling sensor methods the framework can call
	 * @param computed the computed sensors
	 * @param reducers the valid reducers
	 * @return Synthetic bean of the device methods
	 */
	@BuildStep
	SyntheticBeanBuildItem doCreateDeviceMethodsSyntheticBean(
		final InvokerFactoryBuildItem factory,
		final BeanDiscoveryFinishedBuildItem discovery,
		final BeanArchiveIndexBuildItem beanIndex,
		final List<SamplingSensorBuildItem> sampling,
		final List<ComputedSensorBuildItem> computed,
		final List<ReducerBuildItem> reducers) {

		final var samplingMethods = sampling
			.stream()
			.map(SamplingSensorBuildItem::entity);

		final var computedMethods = computed
			.stream()
			.map(ComputedSensorBuildItem::entity);

		final var reducerMethods = reducers
			.stream()
			.map(ReducerBuildItem::entity);

		final var methods = concat(samplingMethods, computedMethods, reducerMethods).toList();

		final var index = beanIndex.getIndex();

		return DeviceMethodsBean.create(factory, discovery, index, methods);
	}

	/**
	 * Finds the sampling entities, the entity fields whose initial value is {@code Source.of(...)}.
	 * The initial value is not in the index, so the step reads the bytecode of the constructors.
	 *
	 * @param entities the entities of all devices
	 * @return One build item per sampling entity
	 */
	@BuildStep
	List<SamplingEntityBuildItem> doFindSamplingEntities(final List<EntityBuildItem> entities) {

		final var loader = Thread
			.currentThread()
			.getContextClassLoader();
		final var sampling = SamplingEntityScanner.scan(entities, loader);

		return sampling;
	}

	/**
	 * Binds the interceptor of sensor methods to the device classes with sensor methods. A call of
	 * a sensor method then returns the value of its entity, and only the sampler or the evaluator
	 * runs the body.
	 *
	 * @param sampling the sampling sensor methods
	 * @param computed the computed sensor methods
	 * @return Transformation of device classes
	 */
	@BuildStep
	AnnotationsTransformerBuildItem doAddSensorMethodBinding(
		final List<SamplingSensorBuildItem> sampling,
		final List<ComputedSensorBuildItem> computed) {

		final var transformation = SensorMethodTransformation.create(sampling, computed);

		return new AnnotationsTransformerBuildItem(transformation);
	}

	/**
	 * Hides entity annotations of sampling entities from ArC, so Quarkus does not inject them and
	 * the fields keep their samples until the start.
	 *
	 * @param sampling the sampling entities
	 * @return Transformation of sampling entities
	 */
	@BuildStep
	AnnotationsTransformerBuildItem doHideSamplingEntitiesFromArc(final List<SamplingEntityBuildItem> sampling) {

		final var transformation = SamplingEntityTransformation.create(sampling);

		return new AnnotationsTransformerBuildItem(transformation);
	}

	/**
	 * Keeps the source beans of sampling entities. Nothing injects them, the framework looks them
	 * up by type at start.
	 *
	 * @param sampling the sampling entities
	 * @return Unremovable source beans
	 */
	@BuildStep
	UnremovableBeanBuildItem doRegisterUnremovableSources(final List<SamplingEntityBuildItem> sampling) {

		final var sources = sampling
			.stream()
			.map(SamplingEntityBuildItem::source)
			.collect(toSet());

		return UnremovableBeanBuildItem.beanTypes(sources);
	}

	/**
	 * Registers the source types of sampling entities for reflection. The framework loads them by
	 * name at start, and a native image finds by name only the registered classes.
	 *
	 * @param sampling the sampling entities
	 * @return Reflection registration, one per source type
	 */
	@BuildStep
	List<ReflectiveClassBuildItem> doRegisterSamplingSourcesForReflection(final List<SamplingEntityBuildItem> sampling) {
		return sampling
			.stream()
			.map(SamplingEntityBuildItem::source)
			.distinct()
			.map(source -> toClassLoadedByName(source, SOURCE_REASON))
			.toList();
	}

	/**
	 * Declares {@link SamplingEntities} as a synthetic singleton bean.
	 *
	 * @param sampling the sampling entities
	 * @return Synthetic bean of the sampling entities
	 */
	@BuildStep
	SyntheticBeanBuildItem doCreateSamplingEntitiesSyntheticBean(final List<SamplingEntityBuildItem> sampling) {
		return SamplingEntitiesBean.create(sampling);
	}

	/**
	 * Registers the classes that declare sampling entities for reflection of fields. The framework
	 * reads the sample from the field and writes the entity state into it at start.
	 *
	 * @param sampling the sampling entities
	 * @return Reflection registration of the declaring classes
	 */
	@BuildStep
	List<ReflectiveClassBuildItem> doRegisterSamplingEntitiesForReflection(final List<SamplingEntityBuildItem> sampling) {

		final var classes = sampling
			.stream()
			.map(field -> field
				.field()
				.declaringClass()
				.name()
				.toString())
			.distinct()
			.toArray(String[]::new);

		if (classes.length == 0) {
			return List.of();
		}

		final var item = ReflectiveClassBuildItem
			.builder(classes)
			.fields()
			.reason("The framework replaces samples in sampling entities at start")
			.build();

		return List.of(item);
	}

	/**
	 * Registers the classes of devices with sampling entities for reflection. The framework loads
	 * them by name at start, and a native image finds by name only the registered classes. A device
	 * can inherit the field from a superclass. Then the class that declares the field, registered
	 * above, is not the class of the device.
	 *
	 * @param sampling the sampling entities
	 * @return Reflection registration, one per device class
	 */
	@BuildStep
	List<ReflectiveClassBuildItem> doRegisterSamplingDevicesForReflection(final List<SamplingEntityBuildItem> sampling) {
		return sampling
			.stream()
			.map(SamplingEntityBuildItem::deviceClassName)
			.distinct()
			.map(device -> toClassLoadedByName(device, DEVICE_REASON))
			.toList();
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
	 * @param config the configuration of the checks
	 * @return One error per problem found
	 */
	@BuildStep
	List<ValidationErrorBuildItem> doValidateEntityDeclarations(
		final ValidationPhaseBuildItem phase,
		final CombinedIndexBuildItem combined,
		final List<EntityBuildItem> entities,
		final ModelConfig config) {

		final var index = combined.getIndex();
		final var units = config.nonStandardUnitsNormalized();
		final var problems = EntityRules.check(index, entities, units);

		return errors(problems);
	}

	/**
	 * Checks entity fields with {@code @Sampling} and sampling entities.
	 *
	 * @param phase the validation phase of ArC, which gives the beans
	 * @param entities the entities of all devices
	 * @param sampled the sampling entities
	 * @return One error per problem found
	 */
	@BuildStep
	List<ValidationErrorBuildItem> doValidateSamplingEntities(
		final ValidationPhaseBuildItem phase,
		final List<EntityBuildItem> entities,
		final List<SamplingEntityBuildItem> sampled) {

		final var context = phase.getContext();
		final var problems = SamplingEntityRules.check(entities, sampled, context);

		return errors(problems);
	}

	/**
	 * Checks the declarations that decide whether a value survives a restart: {@link Transient},
	 * {@link Persistent} and the Java keyword {@code transient} on entity fields.
	 *
	 * @param phase the validation phase of ArC, taken only to run in that phase
	 * @param combined the index of the application
	 * @return One error per problem found
	 */
	@BuildStep
	List<ValidationErrorBuildItem> doValidateEntityPersistence(
		final ValidationPhaseBuildItem phase,
		final CombinedIndexBuildItem combined) {

		final var index = combined.getIndex();
		final var problems = PersistenceRules.check(index);

		return errors(problems);
	}

	/**
	 * Checks that every device identifier fits into MQTT topics and Home Assistant entity ids.
	 *
	 * @param phase the validation phase of ArC, taken only to run in that phase
	 * @param devices the device classes
	 * @return One error per device with an invalid identifier
	 */
	@BuildStep
	List<ValidationErrorBuildItem> doValidateDeviceIds(
		final ValidationPhaseBuildItem phase,
		final List<DeviceClassBuildItem> devices) {

		final var problems = DeviceRules.checkIds(devices);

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
		final var problems = DeviceRules.checkOrphans(index, entities);

		return errors(problems);
	}

	/**
	 * Checks that every observer qualified with an entity can be called. The state of a reducer
	 * is an entity, so its observers are checked too.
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

	/**
	 * Checks the reducers and the {@code @When} entities: one reducer per device, a sealed state,
	 * inputs that exist and match, and {@code @When} entities that the reducer can set.
	 *
	 * @param phase the validation phase of ArC, taken only to run in that phase
	 * @param combined the index of the application
	 * @param entities the entities of all devices, the states of the reducers among them
	 * @return One error per problem found
	 */
	@BuildStep
	List<ValidationErrorBuildItem> doValidateReducers(
		final ValidationPhaseBuildItem phase,
		final CombinedIndexBuildItem combined,
		final List<EntityBuildItem> entities) {

		final var index = combined.getIndex();
		final var problems = ReducerRules.check(index, entities);

		return errors(problems);
	}

	/**
	 * Checks the calls of sensor methods - no two sensor methods call each other. The check reads
	 * the bytecode of the devices, so it finds calls through other methods, in lambdas and in
	 * mixins.
	 *
	 * @param phase the validation phase of ArC, taken only to run in that phase
	 * @param combined the index of the application
	 * @param computed the computed sensors of all devices
	 * @param sampling the sampling sensors of all devices
	 * @return One error per problem found
	 */
	@BuildStep
	List<ValidationErrorBuildItem> doValidateSensorMethodCalls(
		final ValidationPhaseBuildItem phase,
		final CombinedIndexBuildItem combined,
		final List<ComputedSensorBuildItem> computed,
		final List<SamplingSensorBuildItem> sampling) {

		final var index = combined.getIndex();
		final var loader = Thread
			.currentThread()
			.getContextClassLoader();
		final var problems = SensorMethodRules.check(index, computed, sampling, loader);

		return errors(problems);
	}

	/**
	 * Turns the problems of the model into validation errors of ArC, one error per problem.
	 *
	 * @param problems the problems found by a check
	 * @return Validation errors
	 */
	private static List<ValidationErrorBuildItem> errors(final List<ModelException> problems) {
		return problems
			.stream()
			.map(ValidationErrorBuildItem::new)
			.toList();
	}
}
