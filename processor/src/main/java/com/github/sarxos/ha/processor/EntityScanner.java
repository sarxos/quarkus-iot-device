package com.github.sarxos.ha.processor;

import static com.github.sarxos.ha.processor.ApiNames.MEMBER_ANNOTATIONS;
import static com.github.sarxos.ha.processor.ApiNames.PRODUCES;
import static com.github.sarxos.ha.processor.ElementNames.annotationNames;
import static com.github.sarxos.ha.processor.ElementNames.qualifiedName;
import static javax.lang.model.type.TypeKind.DECLARED;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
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
 * The scanner does not check the entities, the extension does it at build time.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityScanner {

	/**
	 * Not used, the class has static methods only.
	 */
	private EntityScanner() {
		// Nope.
	}

	/**
	 * Finds the entities of a device. Fields come first, then methods, each in the order of the
	 * hierarchy - the device class first. Two members can have the same identifier, which is an
	 * error that the extension reports.
	 *
	 * @param device the device class
	 * @return One member per entity field or method
	 */
	static List<EntityMember> scan(final TypeElement device) {

		final var classes = classes(device);
		final var interfaces = interfaces(classes);
		final var fields = fields(classes);
		final var methods = methods(classes, interfaces);

		return Stream
			.concat(fields, methods)
			.map(EntityScanner::member)
			.flatMap(Optional::stream)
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
		return entityAnnotation(element).isPresent();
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
	 * Makes the entity member of a field or a method.
	 *
	 * @param element the field or method
	 * @return The member, empty when the element is not an entity
	 */
	private static Optional<EntityMember> member(final Element element) {
		return entityAnnotation(element).map(annotation -> member(element, annotation));
	}

	/**
	 * Makes the entity member of a field or a method.
	 *
	 * @param element the field or method
	 * @param annotation the qualified name of the entity annotation
	 * @return The member
	 */
	private static EntityMember member(final Element element, final String annotation) {

		final var name = element
			.getSimpleName()
			.toString();

		final var id = EntityNames.id(name);

		return new EntityMember(element, annotation, id);
	}

	/**
	 * Tells which entity annotation a field or a method has. A reducer method counts as an entity
	 * here, because its state is a synthetic entity with its own constant.
	 *
	 * @param element the field or method
	 * @return The qualified name of the annotation, empty when the element is not an entity
	 */
	private static Optional<String> entityAnnotation(final Element element) {
		return annotationNames(element)
			.filter(MEMBER_ANNOTATIONS::contains)
			.findFirst();
	}
}
