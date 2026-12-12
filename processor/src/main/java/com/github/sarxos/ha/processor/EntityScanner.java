package com.github.sarxos.ha.processor;

import static javax.lang.model.element.ElementKind.PACKAGE;
import static javax.lang.model.type.TypeKind.DECLARED;
import static org.apache.commons.lang3.StringUtils.removeStart;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;


/**
 * Finds the entities of a device in the source model of javac. The rules are the same as in
 * {@code EntityScanner} of the extension. A device owns:
 * <ul>
 * <li>the entity fields declared in its class and in all its superclasses,</li>
 * <li>the entity methods declared in its class, in all its superclasses and in all interfaces
 * these classes implement (mixins).</li>
 * </ul>
 * The processor does not depend on the API module, so annotations are found by their names.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityScanner {

	/**
	 * The name of the device annotation.
	 */
	static final String HA_DEVICE = "com.github.sarxos.ha.api.HaDevice";

	/**
	 * The name of the CDI producer annotation. Producer methods carry entity annotations as
	 * qualifiers, so they are not entities.
	 */
	static final String PRODUCES = "jakarta.enterprise.inject.Produces";

	/**
	 * Names of entity annotations and the kinds of entities they declare.
	 */
	static final Map<String, String> ENTITY_KINDS = Map.of(
		"com.github.sarxos.ha.api.Sensor", "Sensor",
		"com.github.sarxos.ha.api.BinarySensor", "Binary sensor",
		"com.github.sarxos.ha.api.Switch", "Switch",
		"com.github.sarxos.ha.api.Numeric", "Numeric");

	/**
	 * Not used, the class has static methods only.
	 */
	private EntityScanner() {
		// Nope.
	}

	/**
	 * Finds the entities of a device. Fields come first, then methods, each in the order of the
	 * hierarchy - the device class first. When two members give the same identifier, only the first
	 * one is returned. The extension reports such a duplicate as an error, and here one constant
	 * keeps the generated code valid until the developer fixes it.
	 *
	 * @param device the device class
	 * @return One constant per entity identifier
	 */
	static List<EntityConstant> scan(final TypeElement device) {

		final var devicePackage = packageOf(device);
		final var classes = classes(device);
		final var interfaces = interfaces(classes);
		final var fields = fields(classes);
		final var methods = methods(classes, interfaces);

		// Identifiers already taken, for example "liquid_level".

		final var taken = new HashSet<String>();

		return Stream
			.concat(fields, methods)
			.map(element -> constant(element, devicePackage))
			.flatMap(Optional::stream)
			.filter(constant -> taken.add(constant.id()))
			.toList();
	}

	/**
	 * Returns the device class and all its superclasses, the device class first. The search stops
	 * when the superclass is not a declared type - after {@link Object}, or when the superclass is
	 * missing and javac has only an error type for it.
	 *
	 * @param device the device class
	 * @return The device class and its superclasses
	 */
	private static List<TypeElement> classes(final TypeElement device) {

		final var classes = new ArrayList<TypeElement>();

		var current = Optional.of(device);

		while (current.isPresent()) {

			final var type = current.get();

			classes.add(type);
			current = typeOf(type.getSuperclass());
		}

		return List.copyOf(classes);
	}

	/**
	 * Returns all interfaces the classes implement, also through other interfaces. Each interface
	 * comes once, in the order it is found.
	 *
	 * @param classes the device class and its superclasses
	 * @return The interfaces of the classes
	 */
	private static List<TypeElement> interfaces(final List<TypeElement> classes) {

		final var found = new ArrayList<TypeElement>();
		final var pending = new ArrayDeque<TypeMirror>();

		// Names already visited, so an interface reached in two ways is read once.

		final var visited = new HashSet<String>();

		classes
			.stream()
			.map(TypeElement::getInterfaces)
			.forEach(pending::addAll);

		while (!pending.isEmpty()) {

			final var mirror = pending.poll();
			final var type = typeOf(mirror);

			// The type is missing when javac cannot resolve the interface. The compiler reports
			// this error itself.

			if (type.isEmpty()) {
				continue;
			}

			final var element = type.get();
			final var name = qualifiedName(element);
			final var first = visited.add(name);

			if (!first) {
				continue;
			}

			found.add(element);
			pending.addAll(element.getInterfaces());
		}

		return List.copyOf(found);
	}

	/**
	 * Returns the type element of a type mirror.
	 *
	 * @param mirror the type mirror, for example a superclass or an interface
	 * @return The type element, empty when the mirror is not a declared type
	 */
	private static Optional<TypeElement> typeOf(final TypeMirror mirror) {

		final var kind = mirror.getKind();

		if (kind != DECLARED) {
			return Optional.empty();
		}

		final var element = ((DeclaredType) mirror).asElement();

		return Optional.of((TypeElement) element);
	}

	/**
	 * Returns the fields of classes. Each field is a candidate. A field is an entity only when it
	 * has an entity annotation.
	 *
	 * @param classes the device class and its superclasses
	 * @return The fields of all classes
	 */
	private static Stream<VariableElement> fields(final List<TypeElement> classes) {
		return classes
			.stream()
			.map(TypeElement::getEnclosedElements)
			.map(ElementFilter::fieldsIn)
			.flatMap(List::stream);
	}

	/**
	 * Returns entity methods of classes and interfaces. A method overridden in a subclass, or in a
	 * class that implements the interface, comes only once - from the most specific type, which is
	 * the first one in the hierarchy. The source model does not show synthetic bridge methods, so
	 * there is no need to skip them like the extension does.
	 *
	 * @param classes the device class and its superclasses
	 * @param interfaces the interfaces of the classes
	 * @return The entity methods
	 */
	private static Stream<ExecutableElement> methods(
		final List<TypeElement> classes,
		final List<TypeElement> interfaces) {

		// Signatures of methods already taken, for example "uptime[]".

		final var taken = new HashSet<String>();

		return Stream
			.concat(classes.stream(), interfaces.stream())
			.map(TypeElement::getEnclosedElements)
			.map(ElementFilter::methodsIn)
			.flatMap(List::stream)
			.filter(EntityScanner::isNotProducer)
			.filter(EntityScanner::isEntity)
			.filter(method -> taken.add(signature(method)));
	}

	/**
	 * Tells whether a method is not a CDI producer.
	 *
	 * @param method the method
	 * @return True when the method has no {@code @Produces} annotation
	 */
	private static boolean isNotProducer(final ExecutableElement method) {

		final var annotations = annotationNames(method);
		final var isProducer = annotations.anyMatch(PRODUCES::equals);

		return !isProducer;
	}

	/**
	 * Tells whether a field or a method has an entity annotation.
	 *
	 * @param element the field or method
	 * @return True when the element declares an entity
	 */
	private static boolean isEntity(final Element element) {
		return entityKind(element).isPresent();
	}

	/**
	 * Returns the signature of a method - its name and the types of its parameters.
	 *
	 * @param method the method
	 * @return The signature, for example {@code uptime[]}
	 */
	private static String signature(final ExecutableElement method) {

		final var name = method.getSimpleName();
		final var parameters = method
			.getParameters()
			.stream()
			.map(VariableElement::asType)
			.map(TypeMirror::toString)
			.toList();

		return name + parameters.toString();
	}

	/**
	 * Makes the constant of an entity field or method.
	 *
	 * @param element the field or method
	 * @param devicePackage the package of the device, also the package of the metamodel
	 * @return The constant, empty when the element is not an entity
	 */
	private static Optional<EntityConstant> constant(
		final Element element,
		final String devicePackage) {
		return entityKind(element).map(kind -> constant(element, kind, devicePackage));
	}

	/**
	 * Makes the constant of an entity field or method.
	 *
	 * @param element the field or method
	 * @param kind the kind of the entity, for example {@code Sensor}
	 * @param devicePackage the package of the device, also the package of the metamodel
	 * @return The constant
	 */
	private static EntityConstant constant(
		final Element element,
		final String kind,
		final String devicePackage) {

		final var member = element
			.getSimpleName()
			.toString();

		final var id = EntityNames.id(member);
		final var name = EntityNames.constant(id);
		final var declaredBy = declaredBy(element, member, devicePackage);

		return new EntityConstant(name, id, kind, declaredBy);
	}

	/**
	 * Makes the javadoc reference to the member that declares an entity, for {@code @link} in the
	 * javadoc of the constant. Methods end with {@code ()}, for example
	 * {@code com.github.sarxos.ha.api.Diagnostics#uptime()}.
	 *
	 * @param element the field or method
	 * @param member the name of the field or method
	 * @param devicePackage the package of the device, also the package of the metamodel
	 * @return The reference, for example {@code Beczkochron#liquidLevel}
	 */
	private static String declaredBy(
		final Element element,
		final String member,
		final String devicePackage) {

		final var owner = (TypeElement) element.getEnclosingElement();
		final var ownerName = typeReference(owner, devicePackage);
		final var method = element instanceof ExecutableElement;

		if (method) {
			return ownerName + "#" + member + "()";
		}

		return ownerName + "#" + member;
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
	private static String typeReference(final TypeElement type, final String devicePackage) {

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
	 * Returns the package of an element. A nested type has its enclosing type as enclosing
	 * element, so the search goes up until it finds the package.
	 *
	 * @param element the element
	 * @return The package name, empty for the unnamed package
	 */
	private static String packageOf(final Element element) {

		var current = element;

		while (current.getKind() != PACKAGE) {
			current = current.getEnclosingElement();
		}

		return ((PackageElement) current)
			.getQualifiedName()
			.toString();
	}

	/**
	 * Tells which kind of entity a field or a method declares.
	 *
	 * @param element the field or method
	 * @return The kind, for example {@code Sensor}, empty when the element is not an entity
	 */
	private static Optional<String> entityKind(final Element element) {
		return annotationNames(element)
			.map(ENTITY_KINDS::get)
			.filter(Objects::nonNull)
			.findFirst();
	}

	/**
	 * Returns the names of the annotations declared on an element.
	 *
	 * @param element the element
	 * @return The qualified names of the annotation types
	 */
	private static Stream<String> annotationNames(final Element element) {
		return element
			.getAnnotationMirrors()
			.stream()
			.map(EntityScanner::annotationName);
	}

	/**
	 * Returns the name of an annotation.
	 *
	 * @param annotation the annotation
	 * @return The qualified name of the annotation type
	 */
	private static String annotationName(final AnnotationMirror annotation) {

		final var type = annotation
			.getAnnotationType()
			.asElement();

		return qualifiedName((TypeElement) type);
	}

	/**
	 * Returns the qualified name of a type.
	 *
	 * @param type the type
	 * @return The qualified name, for example {@code com.github.sarxos.ha.api.Diagnostics}
	 */
	private static String qualifiedName(final TypeElement type) {
		return type
			.getQualifiedName()
			.toString();
	}
}
