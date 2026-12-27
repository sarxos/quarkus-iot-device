package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.REDUCER;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.getMethodReturnType;

import java.util.List;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;

import io.quarkus.builder.item.MultiBuildItem;


/**
 * The state of a reducer, an entity declared by a method with {@code @Reducer}, with the
 * attributes of the annotation. The rules use it to read any reducer. The build produces it only
 * for the valid ones, so only these get an invoker and the reflection of their states. The
 * validation steps report the invalid reducers.
 */
public final class ReducerBuildItem extends MultiBuildItem {

	private final EntityBuildItem entity;

	/**
	 * Creates the build item.
	 *
	 * @param entity the state of the reducer, declared by a method with {@code @Reducer}
	 */
	public ReducerBuildItem(final EntityBuildItem entity) {
		this.entity = entity;
	}

	/**
	 * Returns the state of the reducer as an entity.
	 *
	 * @return The entity of the reducer method
	 */
	public EntityBuildItem entity() {
		return entity;
	}

	/**
	 * Returns the device that owns the reducer.
	 *
	 * @return The device
	 */
	public DeviceClassBuildItem device() {
		return entity.device();
	}

	/**
	 * Returns the reducer method.
	 *
	 * @return The method with {@code @Reducer}
	 */
	public MethodInfo method() {
		return entity.method();
	}

	/**
	 * Returns the identifier of the state.
	 *
	 * @return The method name in snake case, for example {@code heater_state}
	 */
	public String id() {
		return entity.id();
	}

	/**
	 * Returns the name of the state from the annotation.
	 *
	 * @return The value of {@code @Reducer(name)}
	 */
	public String name() {
		return annotation()
			.value("name")
			.asString();
	}

	/**
	 * Returns the sealed type of the state, which the method returns.
	 *
	 * @return The name of the return type
	 */
	public DotName stateType() {
		return getMethodReturnType(entity.method());
	}

	/**
	 * Returns the states the reducer can be in.
	 *
	 * @return The states that can have instances, sorted by name
	 */
	public List<ClassInfo> states() {
		return entity.states();
	}

	/**
	 * Returns the names of the states the reducer can be in.
	 *
	 * @return The names, in the order of the states
	 */
	public List<DotName> stateNames() {
		return states()
			.stream()
			.map(ClassInfo::name)
			.toList();
	}

	/**
	 * Returns the class of the initial state from the annotation.
	 *
	 * @return The value of {@code @Reducer(initial)}
	 */
	public DotName initial() {
		return annotation()
			.value("initial")
			.asClass()
			.name();
	}

	/**
	 * Returns the {@code @Reducer} annotation of the method.
	 *
	 * @return The annotation
	 */
	private AnnotationInstance annotation() {
		return entity
			.method()
			.declaredAnnotation(REDUCER);
	}
}
