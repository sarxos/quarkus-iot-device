package com.github.sarxos.ha.deployment.callgraph;


/**
 * One step of a chain of calls - a method and the line in its source where it calls the next
 * method. The last step of a chain has the line where its body starts. Messages show a step like
 * a frame of a stack trace, so the IDE links it to the code.
 *
 * @param method the method
 * @param source name of the source file, for example {@code Tank.java}, or null when unknown
 * @param line line number in the source, or -1 when unknown
 * @author Bartosz Firyn (sarxos)
 */
public record CallFrame(MethodRef method, String source, int line) {

	/**
	 * Describes the step like a frame of a stack trace, for example
	 * {@code com.example.Tank.volume(Tank.java:42)}. Without a line it is
	 * {@code com.example.Tank.volume(Tank.java)}, and without a source it is
	 * {@code com.example.Tank.volume(Unknown Source)}.
	 *
	 * @return Class, method, source and line
	 * @see StackTraceElement#toString()
	 */
	public String describe() {

		// The internal name uses "/" between packages, a stack trace uses ".". The "$" of a
		// nested class stays, like in a stack trace.

		final var type = method
			.owner()
			.replace('/', '.');
		final var name = method.name();
		final var element = new StackTraceElement(type, name, source, line);

		return element.toString();
	}
}
