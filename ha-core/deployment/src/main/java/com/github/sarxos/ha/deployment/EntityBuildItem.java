package com.github.sarxos.ha.deployment;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.FieldInfo;

import com.github.sarxos.ha.runtime.EntityKind;

import io.quarkus.builder.item.MultiBuildItem;


/**
 * One entity of one device - a {@code State<T>} field with an entity annotation. The field is
 * declared in the device class or in one of its superclasses.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class EntityBuildItem extends MultiBuildItem {

	private final DeviceClassBuildItem device;
	private final String id;
	private final EntityKind kind;
	private final FieldInfo field;
	private final AnnotationInstance annotation;

	/**
	 * Creates the build item.
	 *
	 * @param device the device owning the entity
	 * @param id entity identifier, the field name in snake case
	 * @param kind kind of the entity, given by the annotation
	 * @param field the field declaring the entity
	 * @param annotation the entity annotation of the field
	 */
	public EntityBuildItem(
		final DeviceClassBuildItem device,
		final String id,
		final EntityKind kind,
		final FieldInfo field,
		final AnnotationInstance annotation) {

		this.device = device;
		this.id = id;
		this.kind = kind;
		this.field = field;
		this.annotation = annotation;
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
	 * Returns the field declaring the entity.
	 *
	 * @return Entity field
	 */
	public FieldInfo field() {
		return field;
	}

	/**
	 * Returns the entity annotation of the field.
	 *
	 * @return Entity annotation
	 */
	public AnnotationInstance annotation() {
		return annotation;
	}
}
