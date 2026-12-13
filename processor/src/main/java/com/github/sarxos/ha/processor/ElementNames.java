package com.github.sarxos.ha.processor;

import static javax.lang.model.element.ElementKind.PACKAGE;
import static org.apache.commons.lang3.StringUtils.removeStart;

import java.util.stream.Stream;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;


/**
 * Names of elements in the source model of javac - packages, types and annotations.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ElementNames {

	/**
	 * Not used, the class has static methods only.
	 */
	private ElementNames() {
		// Static helpers only, nothing to create.
	}

	/**
	 * Returns the package of an element. A nested type has its enclosing type as enclosing
	 * element, so the search goes up until it finds the package.
	 *
	 * @param element the element
	 * @return The package name, empty for the unnamed package
	 */
	static String packageOf(final Element element) {

		var current = element;

		while (current.getKind() != PACKAGE) {
			current = current.getEnclosingElement();
		}

		return ((PackageElement) current)
			.getQualifiedName()
			.toString();
	}

	/**
	 * Returns the qualified name of a type.
	 *
	 * @param type the type
	 * @return The qualified name, for example {@code com.github.sarxos.ha.api.Diagnostics}
	 */
	static String qualifiedName(final TypeElement type) {
		return type
			.getQualifiedName()
			.toString();
	}

	/**
	 * Makes the javadoc reference to a type, as seen from the metamodel. The metamodel is in the
	 * package of the device, so a type from this package needs no package name, for example
	 * {@code Beczkochron} or {@code Garden.Soil}. A type from other package, for example a mixin
	 * from a library, needs the qualified name.
	 *
	 * @param type the type
	 * @param devicePackage the package of the device, also the package of the metamodel
	 * @return The reference, for example {@code com.github.sarxos.ha.api.Diagnostics}
	 */
	static String typeReference(final TypeElement type, final String devicePackage) {

		final var qualified = qualifiedName(type);
		final var typePackage = packageOf(type);
		final var isSamePackage = typePackage.equals(devicePackage);

		if (!isSamePackage) {
			return qualified;
		}

		final var prefix = typePackage + ".";

		return removeStart(qualified, prefix);
	}

	/**
	 * Returns the names of the annotations declared on an element.
	 *
	 * @param element the element
	 * @return The qualified names of the annotation types
	 */
	static Stream<String> annotationNames(final Element element) {
		return element
			.getAnnotationMirrors()
			.stream()
			.map(ElementNames::annotationName);
	}

	/**
	 * Returns the name of an annotation.
	 *
	 * @param annotation the annotation
	 * @return The qualified name of the annotation type
	 */
	static String annotationName(final AnnotationMirror annotation) {

		final var type = annotation
			.getAnnotationType()
			.asElement();

		return qualifiedName((TypeElement) type);
	}
}
