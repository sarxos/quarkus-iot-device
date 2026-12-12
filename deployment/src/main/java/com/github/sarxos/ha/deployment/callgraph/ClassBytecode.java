package com.github.sarxos.ha.deployment.callgraph;

import static org.objectweb.asm.ClassReader.SKIP_FRAMES;
import static org.objectweb.asm.Opcodes.ACC_ABSTRACT;
import static org.objectweb.asm.Opcodes.ACC_PRIVATE;
import static org.objectweb.asm.Opcodes.ASM9;
import static org.objectweb.asm.Opcodes.H_INVOKESPECIAL;
import static org.objectweb.asm.Opcodes.H_INVOKESTATIC;
import static org.objectweb.asm.Opcodes.H_NEWINVOKESPECIAL;
import static org.objectweb.asm.Opcodes.INVOKESPECIAL;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;


/**
 * The methods of one class and the calls in their bodies, read from the bytecode with ASM. Calls
 * include the method handles of {@code invokedynamic}, so the body of a lambda and a method
 * reference count as calls. Each call has the line number of the source, so messages can point to
 * the code.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ClassBytecode {

	/**
	 * Line number of a call or a method when the class file has no line numbers, for example when
	 * the class was compiled with {@code -g:none}. The same value as in {@link StackTraceElement}.
	 */
	static final int NO_LINE = -1;

	/**
	 * How the JVM selects the method of a call.
	 */
	enum Dispatch {

		/**
		 * The call goes to the named method - static methods, private methods, constructors and
		 * calls with {@code super}.
		 */
		EXACT,

		/**
		 * The call goes to the most specific override for the object - virtual and interface
		 * methods.
		 */
		VIRTUAL
	}

	/**
	 * One call in the body of a method.
	 *
	 * @param target the method named in the bytecode, which can be overridden
	 * @param dispatch how the JVM selects the method
	 * @param line line number of the call in the source, or {@link #NO_LINE}
	 */
	record Call(MethodRef target, Dispatch dispatch, int line) {}

	/**
	 * Method data, read from the bytecode - the flags the call graph needs and the calls in the
	 * body.
	 *
	 * @param ref the method
	 * @param isPrivate true for a private method, which is never overridden
	 * @param isAbstract true for a method without a body
	 * @param line line number of the first instruction of the body, or {@link #NO_LINE}
	 * @param calls the calls in the body, in the order of the bytecode
	 */
	record MethodData(
		MethodRef ref,
		boolean isPrivate,
		boolean isAbstract,
		int line,
		List<Call> calls) {}

	/**
	 * Name of the source file, for example {@code Tank.java}. It is null when the class file has
	 * no source name, like the file name of a {@link StackTraceElement}.
	 */
	private final String source;

	/**
	 * Methods of the class by name and descriptor, for example {@code volume()D}.
	 */
	private final Map<String, MethodData> methods;

	/**
	 * Creates the bytecode of one class. Use {@link #read(String, ClassLoader)} to read it.
	 *
	 * @param source name of the source file, or null when unknown
	 * @param methods methods of the class by name and descriptor
	 */
	private ClassBytecode(final String source, final Map<String, MethodData> methods) {
		this.source = source;
		this.methods = methods;
	}

	/**
	 * Reads the bytecode of a class.
	 *
	 * @param internalName internal name of the class, for example {@code com/example/Tank}
	 * @param loader the class loader that can see the class file
	 * @return The methods of the class, empty when the class file is not found
	 */
	static Optional<ClassBytecode> read(final String internalName, final ClassLoader loader) {

		// The internal name uses "/" in place of ".", so it is also the path of the class file,
		// for example "com/example/Tank.class".

		final var resource = internalName + ".class";

		try (final var stream = loader.getResourceAsStream(resource)) {

			// The class file is missing when the class comes from a place the build class loader
			// does not see. The class is then not analysed.

			if (stream == null) {
				return Optional.empty();
			}

			final var bytes = stream.readAllBytes();
			final var reader = new ClassReader(bytes);
			final var scanner = new ClassScanner(internalName);

			// The analysis needs the instructions, the line numbers and the name of the source
			// file. The stack map frames (type data for the verifier) are skipped.

			reader.accept(scanner, SKIP_FRAMES);

			final var bytecode = new ClassBytecode(scanner.source, scanner.methods);

			return Optional.of(bytecode);

		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read class file " + resource, e);
		}
	}

	/**
	 * Returns the name of the source file, for example {@code Tank.java}.
	 *
	 * @return Name of the source file, or null when the class file has no source name
	 */
	String source() {
		return source;
	}

	/**
	 * Finds a method declared in this class.
	 *
	 * @param name name of the method
	 * @param descriptor JVM descriptor of the method
	 * @return The method, empty when the class does not declare it
	 */
	Optional<MethodData> method(final String name, final String descriptor) {

		final var method = methods.get(name + descriptor);

		return Optional.ofNullable(method);
	}

	/**
	 * Returns all methods declared in this class.
	 *
	 * @return Methods in the order of the class file
	 */
	Collection<MethodData> methods() {
		return methods.values();
	}

	/**
	 * Visits the methods of one class and collects them with their calls.
	 */
	private static final class ClassScanner extends ClassVisitor {

		/**
		 * Internal name of the class, for example {@code com/example/Tank}.
		 */
		private final String owner;

		/**
		 * Methods of the class by name and descriptor, in the order of the class file.
		 */
		private final Map<String, MethodData> methods = new LinkedHashMap<>();

		/**
		 * Name of the source file, null until ASM visits it or when the class file has none.
		 */
		private String source;

		/**
		 * Creates the visitor for one class.
		 *
		 * @param owner internal name of the class, for example {@code com/example/Tank}
		 */
		ClassScanner(final String owner) {
			super(ASM9);
			this.owner = owner;
		}

		/**
		 * Keeps the name of the source file. ASM calls it before it visits the methods.
		 *
		 * @param source name of the source file, for example {@code Tank.java}
		 * @param debug extra debug data of the class, not used
		 */
		@Override
		public void visitSource(final String source, final String debug) {
			this.source = source;
		}

		/**
		 * Adds one method of the class, and gives ASM the visitor of its body.
		 *
		 * @param access the access flags of the method, for example {@code ACC_PRIVATE}
		 * @param name name of the method
		 * @param descriptor JVM descriptor of the method, for example {@code ()D}
		 * @param signature generic signature of the method, not used
		 * @param exceptions internal names of the declared exceptions, not used
		 * @return Visitor that collects the calls of the method body
		 */
		@Override
		public MethodVisitor visitMethod(
			final int access,
			final String name,
			final String descriptor,
			final String signature,
			final String[] exceptions) {

			// The access is a set of bit flags, one bit for each modifier.

			final var ref = new MethodRef(owner, name, descriptor);
			final var isPrivate = (access & ACC_PRIVATE) != 0;
			final var isAbstract = (access & ACC_ABSTRACT) != 0;

			// ASM gives the instructions of the body to the returned visitor. At the end of the
			// body the visitor adds the method with its calls to the map.

			return new CallScanner(ref, isPrivate, isAbstract, methods);
		}
	}

	/**
	 * Visits the body of one method and collects its calls with their line numbers.
	 */
	private static final class CallScanner extends MethodVisitor {

		/**
		 * The method whose body the visitor reads.
		 */
		private final MethodRef ref;

		/**
		 * True for a private method.
		 */
		private final boolean isPrivate;

		/**
		 * True for a method without a body.
		 */
		private final boolean isAbstract;

		/**
		 * Methods of the class, to which the visitor adds the method at the end of the body.
		 */
		private final Map<String, MethodData> methods;

		/**
		 * Calls of the method body, in the order of the bytecode.
		 */
		private final List<Call> calls = new ArrayList<>();

		/**
		 * Line number of the instructions that ASM visits now.
		 */
		private int line = NO_LINE;

		/**
		 * Line number of the first instruction of the body.
		 */
		private int firstLine = NO_LINE;

		/**
		 * Creates the visitor for the body of one method.
		 *
		 * @param ref the method
		 * @param isPrivate true for a private method
		 * @param isAbstract true for a method without a body
		 * @param methods the methods of the class, to which the visitor adds the method
		 */
		CallScanner(
			final MethodRef ref,
			final boolean isPrivate,
			final boolean isAbstract,
			final Map<String, MethodData> methods) {

			super(ASM9);

			this.ref = ref;
			this.isPrivate = isPrivate;
			this.isAbstract = isAbstract;
			this.methods = methods;
		}

		/**
		 * Keeps the line number of the next instructions. The line number table maps a range of
		 * instructions to a line, and ASM calls this method at the start of each range.
		 *
		 * @param line the line number in the source
		 * @param start the first instruction of the line, not used
		 */
		@Override
		public void visitLineNumber(final int line, final Label start) {

			this.line = line;

			final var isFirst = firstLine == NO_LINE;

			if (isFirst) {
				firstLine = line;
			}
		}

		/**
		 * Adds the method with its calls to the methods of the class. ASM calls it after the last
		 * instruction of the body, also for a method without a body.
		 */
		@Override
		public void visitEnd() {

			final var key = ref.name() + ref.descriptor();
			final var calls = List.copyOf(this.calls);
			final var method = new MethodData(ref, isPrivate, isAbstract, firstLine, calls);

			methods.put(key, method);
		}

		/**
		 * Adds the call of one call instruction - {@code invokestatic}, {@code invokespecial},
		 * {@code invokevirtual} or {@code invokeinterface}.
		 *
		 * @param opcode the call instruction, for example {@code INVOKEVIRTUAL}
		 * @param owner internal name of the class named in the call
		 * @param name name of the called method
		 * @param descriptor JVM descriptor of the called method
		 * @param isInterface true when the owner is an interface, not used
		 */
		@Override
		public void visitMethodInsn(
			final int opcode,
			final String owner,
			final String name,
			final String descriptor,
			final boolean isInterface) {

			final var target = new MethodRef(owner, name, descriptor);
			final var dispatch = dispatchOf(opcode);

			calls.add(new Call(target, dispatch, line));
		}

		/**
		 * Adds the methods of the handles of one {@code invokedynamic} instruction. The compiler
		 * uses this instruction for lambdas, method references and string concatenation.
		 *
		 * @param name name of the dynamic call site, for example {@code apply}
		 * @param descriptor JVM descriptor of the call site, not used
		 * @param bootstrap the bootstrap method, for example {@code LambdaMetafactory.metafactory}
		 * @param arguments the bootstrap arguments, where a handle names the target method
		 */
		@Override
		public void visitInvokeDynamicInsn(
			final String name,
			final String descriptor,
			final Handle bootstrap,
			final Object... arguments) {

			// A lambda or a method reference gives its target method as a handle argument of the
			// bootstrap method. Other arguments, for example the recipe of a string
			// concatenation, are not methods.

			for (final var argument : arguments) {
				if (argument instanceof Handle handle) {
					calls.add(callOf(handle, line));
				}
			}
		}

		/**
		 * Creates the call of a method handle.
		 *
		 * @param handle the method handle of a lambda or a method reference
		 * @param line line number of the {@code invokedynamic} instruction
		 * @return Call of the method the handle points to
		 * @see #dispatchOfHandle(int)
		 */
		private static Call callOf(final Handle handle, final int line) {

			final var target = new MethodRef(handle.getOwner(), handle.getName(), handle.getDesc());
			final var dispatch = dispatchOfHandle(handle.getTag());

			return new Call(target, dispatch, line);
		}

		/**
		 * Tells how the JVM selects the method of a call instruction. The {@code invokestatic}
		 * instruction calls a static method, and {@code invokespecial} calls a constructor, a
		 * private method or a method with {@code super}. Both go to the named method. The
		 * {@code invokevirtual} and {@code invokeinterface} instructions go to the override of
		 * the object.
		 *
		 * @param opcode the call instruction, for example {@code INVOKEVIRTUAL}
		 * @return How the JVM selects the method
		 */
		private static Dispatch dispatchOf(final int opcode) {
			return switch (opcode) {
				case INVOKESTATIC, INVOKESPECIAL -> Dispatch.EXACT;
				default -> Dispatch.VIRTUAL;
			};
		}

		/**
		 * Tells how the JVM selects the method of a method handle. The tag of a handle has the
		 * same meaning as the call instructions in {@link #dispatchOf(int)}, and
		 * {@code H_NEWINVOKESPECIAL} is a constructor reference, for example
		 * {@code ArrayList::new}.
		 *
		 * @param tag the kind of the handle, for example {@code H_INVOKEVIRTUAL}
		 * @return How the JVM selects the method
		 */
		private static Dispatch dispatchOfHandle(final int tag) {
			return switch (tag) {
				case H_INVOKESTATIC, H_INVOKESPECIAL, H_NEWINVOKESPECIAL -> Dispatch.EXACT;
				default -> Dispatch.VIRTUAL;
			};
		}
	}
}
