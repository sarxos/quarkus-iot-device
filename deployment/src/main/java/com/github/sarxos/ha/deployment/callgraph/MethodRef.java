package com.github.sarxos.ha.deployment.callgraph;

import static org.apache.commons.lang3.StringUtils.substringBetween;


/**
 * A method in the bytecode - the class that declares it, its name and its JVM descriptor.
 *
 * @param owner internal name of the declaring class, for example {@code com/example/Tank}
 * @param name name of the method, for example {@code volume}
 * @param descriptor JVM descriptor of the method, for example {@code ()D}
 * @author Bartosz Firyn (sarxos)
 */
public record MethodRef(String owner, String name, String descriptor) {

	/**
	 * Prefix of the names the compiler gives to lambda bodies, for example
	 * {@code lambda$volume$0}.
	 */
	private static final String LAMBDA_PREFIX = "lambda$";

	/**
	 * Describes the method for messages, without the package, for example
	 * {@code Tank#volume()}. A lambda body is described by the method that declares it, for
	 * example {@code lambda in Tank#volume()}.
	 *
	 * @return Class and method name
	 */
	public String describe() {

		final var type = simpleName();
		final var isLambda = name.startsWith(LAMBDA_PREFIX);

		if (!isLambda) {
			return type + "#" + name + "()";
		}

		final var enclosing = substringBetween(name, "$", "$");

		return "lambda in " + type + "#" + enclosing + "()";
	}

	/**
	 * Returns the name of the class without the package and without the outer classes, for
	 * example {@code Tank} for {@code com/example/Test$Tank}.
	 *
	 * @return Simple name of the declaring class
	 */
	private String simpleName() {

		// The lastIndexOf() gives -1 when the character is missing, so the whole text stays.

		final var withoutPackage = owner.substring(owner.lastIndexOf('/') + 1);
		final var withoutOuter = withoutPackage.substring(withoutPackage.lastIndexOf('$') + 1);

		return withoutOuter;
	}
}
