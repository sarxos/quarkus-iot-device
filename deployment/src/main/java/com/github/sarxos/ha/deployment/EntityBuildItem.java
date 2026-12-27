package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.WHEN;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.isField;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.isMethod;

import java.util.List;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.MethodInfo;

import com.github.sarxos.ha.runtime.EntityKind;

import io.quarkus.builder.item.MultiBuildItem;


/**
 * One entity of one device. The entity is one of these:
 * <ul>
 * <li>a {@code State<T>} field with an entity annotation, declared in the device class or in one
 * of its superclasses,</li>
 * <li>a method with an entity annotation, declared in the device class, in a superclass or in an
 * interface the device implements (mixin).</li>
 * </ul>
 */
public final class EntityBuildItem extends MultiBuildItem {

	private final DeviceClassBuildItem device;
	private final String id;
	private final EntityKind kind;
	private final AnnotationTarget target;
	private final AnnotationInstance annotation;
	private final List<ClassInfo> states;

	/**
	 * Creates the build item.
	 *
	 * @param device the device owning the entity
	 * @param id entity identifier, the field or method name in snake case
	 * @param kind kind of the entity, given by the annotation
	 * @param target the field or method declaring the entity
	 * @param annotation the entity annotation of the field or method
	 * @param states the states of a reducer, empty for any other entity
	 */
	public EntityBuildItem(
		final DeviceClassBuildItem device,
		final String id,
		final EntityKind kind,
		final AnnotationTarget target,
		final AnnotationInstance annotation,
		final List<ClassInfo> states) {

		this.device = device;
		this.id = id;
		this.kind = kind;
		this.target = target;
		this.annotation = annotation;
		this.states = List.copyOf(states);
	}

	/**
	 * Returns the device owning the entity.
	 *
	 * @return Device
	 */
	public DeviceClassBuildItem device() {
		return device;
	}

	/**
	 * Returns the entity identifier.
	 *
	 * @return Entity identifier
	 */
	public String id() {
		return id;
	}

	/**
	 * Returns the kind of the entity.
	 *
	 * @return Entity kind
	 */
	public EntityKind kind() {
		return kind;
	}

	/**
	 * Returns the field or method declaring the entity.
	 *
	 * @return Entity field or method
	 */
	public AnnotationTarget target() {
		return target;
	}

	/**
	 * Indicates whether a field declares the entity.
	 *
	 * @return True for a field, false for a method
	 */
	public boolean isFieldEntity() {
		return isField(target);
	}

	/**
	 * Indicates whether a method declares the entity.
	 *
	 * @return True for a method, false for a field
	 */
	public boolean isMethodEntity() {
		return isMethod(target);
	}

	/**
	 * Returns the field declaring the entity.
	 *
	 * @return Entity field
	 * @throws IllegalArgumentException when a method declares the entity
	 */
	public FieldInfo field() {
		return target.asField();
	}

	/**
	 * Returns the method declaring the entity.
	 *
	 * @return Entity method
	 * @throws IllegalArgumentException when a field declares the entity
	 */
	public MethodInfo method() {
		return target.asMethod();
	}

	/**
	 * Returns the entity annotation of the field or method.
	 *
	 * @return Entity annotation
	 */
	public AnnotationInstance annotation() {
		return annotation;
	}

	/**
	 * Returns the states the reducer can be in, for example {@code Idle} and {@code Heating}. The
	 * validation steps report a reducer without a sealed state type, and such a reducer has none.
	 *
	 * @return The states sorted by name, empty for an entity that is not a reducer
	 */
	public List<ClassInfo> states() {
		return states;
	}

	/**
	 * Indicates whether this entity shows a state of the reducer of its device.
	 *
	 * @return True for an entity field with {@code @When}
	 */
	public boolean hasWhen() {
		return isFieldEntity() && field().hasDeclaredAnnotation(WHEN);
	}

	/**
	 * Returns the state of the reducer in which this entity is ON. Call it only when
	 * {@link #hasWhen()} is true.
	 *
	 * @return The class from {@code @When}
	 */
	public DotName when() {
		return field()
			.declaredAnnotation(WHEN)
			.value()
			.asClass()
			.name();
	}
}
