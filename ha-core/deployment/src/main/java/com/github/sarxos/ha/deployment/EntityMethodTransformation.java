package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_ANNOTATIONS;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTransformation;
import org.jboss.jandex.AnnotationTransformation.TransformationContext;


/**
 * Hides entity annotations of entity methods from ArC.
 * <p>
 * Entity annotations are qualifiers. ArC sees a bean method with a qualifier as a producer method,
 * also without {@code @Produces}. A sensor method would then become a producer of a new bean, and
 * each of its parameters would become an injection point. ArC would then stop the build with its
 * own error, before the extension can give a clear message.
 * <p>
 * Only ArC does not see the annotations. The extension reads entity methods from the combined
 * index, which keeps them.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityMethodTransformation {

	private EntityMethodTransformation() {
		// Philosopher's stone - transforms shit into gold.
	}

	/**
	 * Creates the transformation. It removes entity annotations from methods, so that ArC does not
	 * make producer beans from entity methods. Real producer methods and synthetic methods keep
	 * the annotations. There the annotations are qualifiers, and ArC must see them.
	 *
	 * @return Transformation for ArC
	 */
	static AnnotationTransformation create() {
		return AnnotationTransformation
			.forMethods()
			.whenMethod(EntityScanner::isEntityCandidate)
			.transform(EntityMethodTransformation::removeEntityAnnotations);
	}

	private static void removeEntityAnnotations(final TransformationContext context) {
		context.remove(EntityMethodTransformation::isEntityAnnotation);
	}

	private static boolean isEntityAnnotation(final AnnotationInstance annotation) {

		final var name = annotation.name();
		final var entity = ENTITY_ANNOTATIONS.contains(name);

		return entity;
	}
}
