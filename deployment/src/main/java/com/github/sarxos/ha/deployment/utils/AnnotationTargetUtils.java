package com.github.sarxos.ha.deployment.utils;

import static org.jboss.jandex.AnnotationTarget.Kind.CLASS;
import static org.jboss.jandex.AnnotationTarget.Kind.FIELD;
import static org.jboss.jandex.AnnotationTarget.Kind.METHOD;
import static org.jboss.jandex.AnnotationTarget.Kind.METHOD_PARAMETER;

import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;


/**
 * Checks and reads the elements that annotations stand on, for example fields and methods.
 */
public final class AnnotationTargetUtils {

	private AnnotationTargetUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Checks whether the element is a field.
	 *
	 * @param target the annotated element
	 * @return True for a field
	 */
	public static boolean isField(final AnnotationTarget target) {
		return target.kind() == FIELD;
	}

	/**
	 * Checks whether the element is a method.
	 *
	 * @param target the annotated element
	 * @return True for a method
	 */
	public static boolean isMethod(final AnnotationTarget target) {
		return target.kind() == METHOD;
	}

	/**
	 * Checks whether the element is a parameter of a method.
	 *
	 * @param target the annotated element
	 * @return True for a parameter
	 */
	public static boolean isMethodParameter(final AnnotationTarget target) {
		return target.kind() == METHOD_PARAMETER;
	}

	/**
	 * Checks whether the element is a type.
	 *
	 * @param target the annotated element
	 * @return True for a class, an interface or a record
	 */
	public static boolean isType(final AnnotationTarget target) {
		return target.kind() == CLASS;
	}

	/**
	 * Returns the name of the type that a method returns.
	 *
	 * @param method the method
	 * @return Name of the return type
	 * @throws IllegalArgumentException when the element is not a method
	 */
	public static DotName getMethodReturnType(final AnnotationTarget method) {
		return method
			.asMethod()
			.returnType()
			.name();
	}

	/**
	 * Returns the name of a field or a method.
	 *
	 * @param member the field or method
	 * @return Name from the source code
	 * @throws IllegalArgumentException when the element is not a field nor a method
	 */
	public static String getMemberName(final AnnotationTarget member) {
		return switch (member.kind()) {
			case FIELD -> member
				.asField()
				.name();
			case METHOD -> member
				.asMethod()
				.name();
			default -> throw notMember(member);
		};
	}

	/**
	 * Returns the class that declares a field or a method.
	 *
	 * @param member the field or method
	 * @return The declaring class
	 * @throws IllegalArgumentException when the element is not a field nor a method
	 */
	public static ClassInfo getDeclaringClass(final AnnotationTarget member) {
		return switch (member.kind()) {
			case FIELD -> member
				.asField()
				.declaringClass();
			case METHOD -> member
				.asMethod()
				.declaringClass();
			default -> throw notMember(member);
		};
	}

	/**
	 * Creates the exception for an element that is not a member of a class.
	 *
	 * @param target the annotated element
	 * @return The exception
	 */
	private static IllegalArgumentException notMember(final AnnotationTarget target) {
		return new IllegalArgumentException("Not a field nor a method: " + target);
	}
}
