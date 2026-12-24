package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_ANNOTATIONS;
import static java.util.stream.Collectors.toUnmodifiableSet;

import java.util.List;
import java.util.Set;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTransformation;
import org.jboss.jandex.AnnotationTransformation.TransformationContext;
import org.jboss.jandex.FieldInfo;


/**
 * Hides entity annotations of sampling entities from ArC.
 * <p>
 * Entity annotations are qualifiers, and Quarkus adds {@code @Inject} to every field with a
 * qualifier. Injection would replace the {@code Source} given in the field declaration before the
 * framework can read it. Without the annotation ArC does not inject the field, and the field keeps
 * the sample until {@code EntitySampler} replaces it at start.
 * <p>
 * The transformation runs with the default priority, before the one of Quarkus that adds
 * {@code @Inject}. Only ArC does not see the annotations. The extension reads entity fields from
 * the combined index, which keeps them.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SamplingEntityTransformation {

	private SamplingEntityTransformation() {
		// Now you see me, now you do not.
	}

	/**
	 * Creates the transformation for the given sampling entities.
	 *
	 * @param sampling the sampling entities
	 * @return Transformation for ArC
	 */
	static AnnotationTransformation create(final List<SamplingEntityBuildItem> sampling) {

		final var keys = sampling
			.stream()
			.map(SamplingEntityBuildItem::field)
			.map(SamplingEntityTransformation::key)
			.collect(toUnmodifiableSet());

		return AnnotationTransformation
			.forFields()
			.whenField(field -> isSampled(keys, field))
			.transform(SamplingEntityTransformation::removeEntityAnnotations);
	}

	private static boolean isSampled(final Set<String> keys, final FieldInfo field) {
		return keys.contains(key(field));
	}

	private static String key(final FieldInfo field) {
		return field.declaringClass().name() + "#" + field.name();
	}

	private static void removeEntityAnnotations(final TransformationContext context) {
		context.remove(SamplingEntityTransformation::isEntityAnnotation);
	}

	private static boolean isEntityAnnotation(final AnnotationInstance annotation) {
		return ENTITY_ANNOTATIONS.contains(annotation.name());
	}
}
