package com.github.sarxos.ha.deployment;

import static java.util.stream.Collectors.groupingBy;
import static org.objectweb.asm.ClassReader.SKIP_FRAMES;
import static org.objectweb.asm.Opcodes.ASM9;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;
import static org.objectweb.asm.Opcodes.PUTFIELD;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.jandex.DotName;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;

import com.github.sarxos.ha.api.Sample;


/**
 * Finds entity fields whose initial value is {@code Sample.of(...)}.
 * <p>
 * The initial value of a field is not in the index. The compiler puts it into every constructor of
 * the class, as instructions before the constructor body. The scanner reads the bytecode of the
 * constructors and looks for this sequence:
 *
 * <pre>
 * invokedynamic   apply:()Ljava/util/function/Function;   // the sampler
 * invokestatic    Sample.of(Function)State
 * putfield        leak:State
 * </pre>
 *
 * The {@code invokedynamic} instruction gives the sampler type with the generic types filled in,
 * for example {@code (MoistureProbe)Boolean}. Its parameter is the type of the source bean.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SamplingEntityScanner {

	/**
	 * Internal name of {@link Sample}, as the bytecode names it.
	 */
	private static final String SAMPLE = Type.getInternalName(Sample.class);

	/**
	 * Name of the factory method of {@link Sample}.
	 */
	private static final String OF = "of";

	/**
	 * Name of constructors in the bytecode.
	 */
	private static final String CONSTRUCTOR = "<init>";

	/**
	 * Index of the sampler type with filled generic types in the arguments of
	 * {@code LambdaMetafactory.metafactory}. Index 0 is the erased type and index 1 is the target
	 * method.
	 */
	private static final int INSTANTIATED_TYPE = 2;

	/**
	 * Sampler type for a {@code Sample.of} whose argument is not a lambda written in place, for
	 * example a variable or a call that returns a function. The bytecode then does not tell the
	 * source type, so the source is {@code Object}, which {@link SamplingEntityRules} rejects.
	 */
	private static final Type UNKNOWN_SAMPLER = Type.getMethodType(
		Type.getType(Object.class),
		Type.getType(Object.class));

	private SamplingEntityScanner() {
		// Reads bytecode, so you do not have to.
	}

	/**
	 * Finds the sampling entities among the entity fields.
	 *
	 * @param entities the entities of all devices
	 * @param loader the class loader that can see the class files of the devices
	 * @return One build item per sampling entity
	 */
	static List<SamplingEntityBuildItem> scan(final List<EntityBuildItem> entities, final ClassLoader loader) {

		final var byClass = entities
			.stream()
			.filter(EntityBuildItem::isField)
			.collect(groupingBy(entity -> entity
				.field()
				.declaringClass()
				.name()));

		final var sampled = new ArrayList<SamplingEntityBuildItem>();

		byClass.forEach((owner, fields) -> sampled.addAll(scan(owner, fields, loader)));

		return sampled;
	}

	private static List<SamplingEntityBuildItem> scan(
		final DotName owner,
		final List<EntityBuildItem> fields,
		final ClassLoader loader) {

		final var internalName = owner
			.toString()
			.replace('.', '/');
		final var found = read(internalName, loader);
		final var sampled = new ArrayList<SamplingEntityBuildItem>();

		// A class with two constructors has the initializers in both, so the same field can be
		// found twice. The first one wins.

		for (final var entity : fields) {

			final var name = entity
				.field()
				.name();
			final var assignment = found.get(name);

			if (assignment != null) {
				sampled.add(new SamplingEntityBuildItem(entity, assignment.source));
			}
		}

		return sampled;
	}

	private static Map<String, Assignment> read(final String internalName, final ClassLoader loader) {

		final var resource = internalName + ".class";

		try (final var stream = loader.getResourceAsStream(resource)) {

			if (stream == null) {
				return Map.of();
			}

			final var reader = new ClassReader(stream.readAllBytes());
			final var visitor = new ConstructorVisitor(internalName);

			reader.accept(visitor, SKIP_FRAMES);

			return visitor.assignments;

		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read class file " + resource, e);
		}
	}

	/**
	 * One field assigned from {@code Sample.of(...)}.
	 *
	 * @param source type of the source bean
	 */
	private record Assignment(DotName source) {}

	/**
	 * Visits the constructors of one class.
	 */
	private static final class ConstructorVisitor extends ClassVisitor {

		private final String owner;

		private final Map<String, Assignment> assignments = new HashMap<>();

		ConstructorVisitor(final String owner) {
			super(ASM9);
			this.owner = owner;
		}

		@Override
		public MethodVisitor visitMethod(
			final int access,
			final String name,
			final String descriptor,
			final String signature,
			final String[] exceptions) {

			if (!CONSTRUCTOR.equals(name)) {
				return null;
			}

			return new AssignmentVisitor(owner, assignments);
		}
	}

	/**
	 * Visits the body of one constructor and finds the sequence of instructions described in
	 * {@link SamplingEntityScanner}. Each step keeps what it found until the next step needs it.
	 */
	private static final class AssignmentVisitor extends MethodVisitor {

		private final String owner;

		private final Map<String, Assignment> assignments;

		/**
		 * Sampler type of the last {@code invokedynamic}, null when there was none.
		 */
		private Type lastLambda;

		/**
		 * Sampler type given to the last {@code Sample.of}, null until the call is found.
		 */
		private Type pendingSample;

		AssignmentVisitor(final String owner, final Map<String, Assignment> assignments) {
			super(ASM9);
			this.owner = owner;
			this.assignments = assignments;
		}

		@Override
		public void visitInvokeDynamicInsn(
			final String name,
			final String descriptor,
			final Handle bootstrap,
			final Object... arguments) {

			final var isLambda = arguments.length > INSTANTIATED_TYPE
				&& arguments[INSTANTIATED_TYPE] instanceof Type;

			lastLambda = isLambda ? (Type) arguments[INSTANTIATED_TYPE] : null;
		}

		@Override
		public void visitMethodInsn(
			final int opcode,
			final String owner,
			final String name,
			final String descriptor,
			final boolean isInterface) {

			final var isSampleOf = opcode == INVOKESTATIC
				&& SAMPLE.equals(owner)
				&& OF.equals(name);

			// The argument is evaluated just before the call. Only an invokedynamic there is a lambda
			// or a method reference written in the declaration. Any other argument is recorded too,
			// so the build reports it instead of letting CDI inject the field over the sample.

			if (isSampleOf) {
				pendingSample = lastLambda != null ? lastLambda : UNKNOWN_SAMPLER;
			} else {
				pendingSample = null;
			}

			lastLambda = null;
		}

		// A lambda is the argument of Sample.of only when the call comes right after it. Any other
		// instruction between them, for example a read of a variable, means another argument, so
		// the lambda is forgotten.

		@Override
		public void visitInsn(final int opcode) {
			lastLambda = null;
		}

		@Override
		public void visitIntInsn(final int opcode, final int operand) {
			lastLambda = null;
		}

		@Override
		public void visitVarInsn(final int opcode, final int variable) {
			lastLambda = null;
		}

		@Override
		public void visitTypeInsn(final int opcode, final String type) {
			lastLambda = null;
		}

		@Override
		public void visitLdcInsn(final Object value) {
			lastLambda = null;
		}

		@Override
		public void visitJumpInsn(final int opcode, final Label label) {
			lastLambda = null;
		}

		@Override
		public void visitFieldInsn(final int opcode, final String owner, final String name, final String descriptor) {

			lastLambda = null;

			final var isAssignment = opcode == PUTFIELD
				&& this.owner.equals(owner)
				&& pendingSample != null;

			if (isAssignment) {
				assignments.putIfAbsent(name, assignment(pendingSample));
			}

			pendingSample = null;
		}

		private static Assignment assignment(final Type sampler) {

			final var source = sampler.getArgumentTypes()[0];

			return new Assignment(dotName(source));
		}

		private static DotName dotName(final Type type) {
			return DotName.createSimple(type.getClassName());
		}
	}
}
