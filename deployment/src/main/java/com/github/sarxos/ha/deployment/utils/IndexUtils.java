package com.github.sarxos.ha.deployment.utils;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;


/**
 * Finds annotated elements in the index of the application. The results are in the order of the
 * given annotations, so the build reports problems in the same order every time.
 */
public final class IndexUtils {

	private IndexUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Finds the fields with any of the annotations, each field once.
	 *
	 * @param index the index of the application
	 * @param annotations names of the annotations
	 * @return The annotated fields
	 */
	public static Stream<FieldInfo> findFieldsWith(final IndexView index, final List<DotName> annotations) {
		return findElementsWith(index, annotations)
			.filter(AnnotationTargetUtils::isField)
			.map(AnnotationTarget::asField)
			.distinct();
	}

	/**
	 * Finds the types with any of the annotations, each type once.
	 *
	 * @param index the index of the application
	 * @param annotations names of the annotations
	 * @return The annotated classes, interfaces and records
	 */
	public static Stream<ClassInfo> findTypesWith(final IndexView index, final List<DotName> annotations) {
		return findElementsWith(index, annotations)
			.filter(AnnotationTargetUtils::isType)
			.map(AnnotationTarget::asClass)
			.distinct();
	}

	/**
	 * Finds the methods with any of the annotations, each method once.
	 *
	 * @param index the index of the application
	 * @param annotations names of the annotations
	 * @return The annotated methods
	 */
	public static Stream<MethodInfo> findMethodsWith(final IndexView index, final List<DotName> annotations) {
		return findElementsWith(index, annotations)
			.filter(AnnotationTargetUtils::isMethod)
			.map(AnnotationTarget::asMethod)
			.distinct();
	}

	/**
	 * Finds everything that has any of the annotations - fields, types, methods and parameters. An
	 * element with two of the annotations comes twice.
	 *
	 * @param index the index of the application
	 * @param annotations names of the annotations
	 * @return The annotated elements
	 */
	public static Stream<AnnotationTarget> findElementsWith(final IndexView index, final List<DotName> annotations) {
		return findAnnotations(index, annotations).map(AnnotationInstance::target);
	}

	/**
	 * Finds all uses of the annotations.
	 *
	 * @param index the index of the application
	 * @param annotations names of the annotations
	 * @return The uses, each with the element it stands on
	 */
	public static Stream<AnnotationInstance> findAnnotations(final IndexView index, final List<DotName> annotations) {
		return annotations
			.stream()
			.map(index::getAnnotations)
			.flatMap(Collection::stream);
	}
}
