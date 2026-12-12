package com.github.sarxos.ha.deployment.callgraph;

import static com.github.sarxos.ha.deployment.callgraph.ClassBytecode.NO_LINE;
import static java.util.function.Predicate.not;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.github.sarxos.ha.deployment.callgraph.ClassBytecode.Call;
import com.github.sarxos.ha.deployment.callgraph.ClassBytecode.Dispatch;
import com.github.sarxos.ha.deployment.callgraph.ClassBytecode.MethodData;


/**
 * Calls between the methods of one device - methods of the device class, its superclasses and its
 * interfaces (mixins), and the bodies of lambdas in them. Calls to other classes are not part of
 * the graph.
 * <p>
 * A virtual call goes to the most specific override for the device, because the device bean is
 * the object the framework calls. For example, a default method of a mixin that calls
 * {@code level()} calls the {@code level()} of the device class.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class CallGraph {

	/**
	 * One call to a method of the device.
	 *
	 * @param callee the method of the device that the call runs
	 * @param line line number of the call in the source of the caller
	 */
	private record Edge(MethodRef callee, int line) {}

	/**
	 * The device class and its superclasses, the device class first.
	 */
	private final List<ClassBytecode> classes;

	/**
	 * The interfaces of the device, in the order they are found.
	 */
	private final List<ClassBytecode> interfaces;

	/**
	 * All types of the device by internal name, for example {@code com/example/Tank}.
	 */
	private final Map<String, ClassBytecode> types;

	/**
	 * Creates the graph. Use {@link #of(List, List, ClassLoader)} to read the bytecode first.
	 *
	 * @param classes the device class and its superclasses, the device class first
	 * @param interfaces the interfaces of the device
	 * @param types all types of the device by internal name
	 */
	private CallGraph(
		final List<ClassBytecode> classes,
		final List<ClassBytecode> interfaces,
		final Map<String, ClassBytecode> types) {

		this.classes = classes;
		this.interfaces = interfaces;
		this.types = types;
	}

	/**
	 * Reads the bytecode of the types of a device. A type whose class file is not found is not
	 * part of the graph.
	 *
	 * @param classNames the device class and its superclasses, the device class first
	 * @param interfaceNames the interfaces of the device
	 * @param loader the class loader that can see the class files
	 * @return The call graph of the device
	 */
	public static CallGraph of(
		final List<String> classNames,
		final List<String> interfaceNames,
		final ClassLoader loader) {

		final var types = new LinkedHashMap<String, ClassBytecode>();
		final var classes = read(classNames, loader, types);
		final var interfaces = read(interfaceNames, loader, types);

		return new CallGraph(classes, interfaces, types);
	}

	/**
	 * Finds the method without parameters that the device runs for the name - the most specific
	 * override.
	 *
	 * @param name name of the method
	 * @return The method, empty when the device has no such method with a body
	 */
	public Optional<MethodRef> resolveNoArg(final String name) {

		// The JVM names a method by its name and its descriptor. The descriptor has the parameter
		// types in parentheses and then the return type, for example "()D" for "double level()"
		// and "(I)V" for "void set(int)". A sensor method has no parameters, so its descriptor
		// starts with "()". The caller knows only the name from the index, not the return type,
		// so "()" is a prefix. It matches only methods without parameters, with any return type.

		return resolveVirtual(name, "()");
	}

	/**
	 * Finds the shortest chain of calls from a method to one of the targets. The first method of
	 * the chain is {@code from} and the last is a target. The result is empty when no target can
	 * be reached.
	 *
	 * @param from the method where the chain starts
	 * @param targets the methods where the chain can end
	 * @return The steps of the chain, each with the line of the call
	 */
	public Optional<List<CallFrame>> findPath(final MethodRef from, final Set<MethodRef> targets) {

		// The search is a breadth first search (BFS) on the call graph. The methods are the nodes,
		// and each call is an edge from the caller to the callee. BFS visits the nodes in layers
		// by distance from the start:
		//
		// - layer 0 is the start method,
		// - layer 1 is the methods the start calls,
		// - layer 2 is the methods that layer 1 calls, and so on.
		//
		// A FIFO queue gives this order. BFS takes a node from the head of the queue and adds the
		// nodes it calls to the tail. All nodes of one layer are in the queue before the nodes of
		// the next layer, so BFS visits a node only after all nodes that are nearer to the start.
		// Thus the first time BFS reaches a target, no shorter chain to a target exists. A short
		// chain makes a short error message.
		//
		// Depth first search (DFS) follows one chain to its end before it tries the next chain.
		// DFS also finds a target, but not always by the shortest chain.
		//
		// BFS visits each node once, so a cycle in the graph (a() calls b() and b() calls a())
		// does not make an infinite loop. The cost is linear in the number of methods and calls.
		//
		// The previous map holds, for each visited method, the frame of the method from which BFS
		// reached it first - the caller and the line of the call. It marks the visited methods,
		// and path() follows it back to build the chain. The pending queue holds the methods that
		// BFS reached, but whose calls it did not read yet.

		final var previous = new HashMap<MethodRef, CallFrame>();
		final var pending = new ArrayDeque<MethodRef>();

		// The start points to its own frame. This marks it as visited. The path() stops at the
		// start, so it never reads this frame.

		previous.put(from, frame(from, NO_LINE));
		pending.add(from);

		// Each round of the loop takes the oldest method from the queue (current) and reads the
		// methods it calls (callees). For each callee:
		//
		// 1. When the callee is a target, the search stops. BFS builds the chain from the start
		//    to current, adds the callee at the end and returns the chain.
		// 2. When BFS visited the callee before, it skips the callee. The first visit was by a
		//    chain that is not longer, so the new chain gives nothing.
		// 3. Else BFS records that it reached the callee from current, and adds the callee to
		//    the tail of the queue, to read its calls later.
		//
		// The target check comes before the visit check. A target can be a visited method - the
		// start itself, when findCycle() searches a chain back to the start.
		//
		// The loop stops when the queue is empty. Then BFS visited all methods the start can
		// reach, and none of them calls a target, so no chain exists.

		while (!pending.isEmpty()) {

			final var current = pending.poll();
			final var edges = callees(current).toList();

			for (final var edge : edges) {

				final var callee = edge.callee();
				final var caller = frame(current, edge.line());
				final var isTarget = targets.contains(callee);

				if (isTarget) {
					return Optional.of(path(previous, from, caller, callee));
				}

				// The putIfAbsent() gives null only when the method was not visited yet. A method
				// called from many places, or called again in a loop, is followed once.

				final var isFirstVisit = previous.putIfAbsent(callee, caller) == null;

				if (!isFirstVisit) {
					continue;
				}

				pending.add(callee);
			}
		}

		return Optional.empty();
	}

	/**
	 * Finds the shortest chain of calls from a method back to the same method - a cycle. The first
	 * and the last method of the chain is the given method, for example {@code [a, b, a]} for
	 * {@code a() -> b() -> a()}. The result is empty when the method never calls itself.
	 *
	 * @param method the method where the cycle starts and ends
	 * @return The steps of the cycle, each with the line of the call
	 * @see #findPath(MethodRef, Set)
	 */
	public Optional<List<CallFrame>> findCycle(final MethodRef method) {

		final var targets = Set.of(method);
		final var cycle = findPath(method, targets);

		return cycle;
	}

	/**
	 * Returns the calls of a method to other methods of the device. Calls to other classes are
	 * skipped.
	 *
	 * @param method the calling method
	 * @return Calls to methods of the device, in the order of the bytecode
	 * @see #edge(Call)
	 */
	private Stream<Edge> callees(final MethodRef method) {
		return methodData(method)
			.stream()
			.map(MethodData::calls)
			.flatMap(List::stream)
			.map(this::edge)
			.flatMap(Optional::stream);
	}

	/**
	 * Finds the method of the device that a call runs, and keeps the line of the call.
	 *
	 * @param call the call from the bytecode
	 * @return The call to a method of the device, empty when the call goes outside the device
	 * @see #resolve(Call)
	 */
	private Optional<Edge> edge(final Call call) {

		final var line = call.line();

		return resolve(call).map(callee -> new Edge(callee, line));
	}

	/**
	 * Creates the frame of a method of the device.
	 *
	 * @param method the method
	 * @param line line number in the source, or {@link ClassBytecode#NO_LINE}
	 * @return Frame with the source file of the class that declares the method
	 */
	private CallFrame frame(final MethodRef method, final int line) {

		final var owner = types.get(method.owner());
		final var source = owner.source();

		return new CallFrame(method, source, line);
	}

	/**
	 * Returns the line where the body of a method starts.
	 *
	 * @param method the method
	 * @return Line of the first instruction, or {@link ClassBytecode#NO_LINE}
	 */
	private int firstLine(final MethodRef method) {
		return methodData(method)
			.map(MethodData::line)
			.orElse(NO_LINE);
	}

	/**
	 * Finds the method of the device that a call runs.
	 *
	 * @param call the call from the bytecode
	 * @return The method that runs, empty when the call goes outside the device
	 * @see #resolveVirtual(String, String)
	 */
	private Optional<MethodRef> resolve(final Call call) {

		final var target = call.target();
		final var owner = types.get(target.owner());

		// The call goes to a class outside the device, for example to the JDK.

		if (owner == null) {
			return Optional.empty();
		}

		// The bytecode names the class of the call (the owner), but the method can be declared
		// higher in the hierarchy, or overridden lower. The declared method is the one the owner
		// itself has, if any.

		final var declared = owner.method(target.name(), target.descriptor());
		final var isExact = call.dispatch() == Dispatch.EXACT;
		final var isPrivate = declared
			.map(MethodData::isPrivate)
			.orElse(false);

		// A private method is never overridden, so the call goes to the declared method even when
		// the bytecode calls it as a virtual method. An exact call (static method, super call)
		// also goes to the declared method. When the owner does not declare it, for example a
		// static method of a superclass called through the subclass, the search continues in the
		// whole hierarchy.

		if (isExact || isPrivate) {
			return declared
				.filter(not(MethodData::isAbstract))
				.map(MethodData::ref)
				.or(() -> resolveVirtual(target.name(), target.descriptor()));
		}

		// A virtual call goes to the override the device has, wherever the owner is. The device
		// bean is the object the framework calls, so "this" is always the device.

		return resolveVirtual(target.name(), target.descriptor());
	}

	/**
	 * Finds the most specific method with a body - first in the classes, from the device class
	 * up, then in the interfaces.
	 *
	 * @param name name of the method
	 * @param descriptor full descriptor or parameter part, for example {@code ()D} or {@code ()}
	 * @return The method, empty when the device has no such method with a body
	 * @see #matches(String, String)
	 */
	private Optional<MethodRef> resolveVirtual(final String name, final String descriptor) {

		// The order is the order of the JVM - a class wins over its superclass, and a class wins
		// over a default method of an interface. An abstract method has no body to run, and a
		// private method is never the target of a virtual call, so both are skipped.

		return Stream
			.concat(classes.stream(), interfaces.stream())
			.map(ClassBytecode::methods)
			.flatMap(Collection::stream)
			.filter(not(MethodData::isAbstract))
			.filter(not(MethodData::isPrivate))
			.map(MethodData::ref)
			.filter(refWithName(name))
			.filter(refWithDescriptor(descriptor))
			.findFirst();
	}

	/**
	 * Creates a predicate that tells whether a method has the name.
	 *
	 * @param name name of the method, for example {@code level}
	 * @return Predicate true for a method with the name
	 */
	private static Predicate<MethodRef> refWithName(final String name) {
		return ref -> Objects.equals(ref.name(), name);
	}

	/**
	 * Creates a predicate that tells whether a method matches the descriptor.
	 *
	 * @param descriptor full descriptor or parameter part, for example {@code ()D} or {@code ()}
	 * @return Predicate true for a method that matches the descriptor
	 * @see #matches(String, String)
	 */
	private static Predicate<MethodRef> refWithDescriptor(final String descriptor) {
		return ref -> matches(ref.descriptor(), descriptor);
	}

	/**
	 * Tells whether the descriptor of a method matches the expected descriptor. The descriptor
	 * comes from the bytecode of a method of the device, so it is always a full descriptor. The
	 * expected descriptor comes from the caller and has one of these forms:
	 * <ul>
	 * <li>a full descriptor from a call instruction, for example {@code (I)V} - it matches only
	 * the same descriptor, so {@code (I)V} matches {@code (I)V}, but not {@code (J)V} or
	 * {@code (I)D},</li>
	 * <li>only the parameter part, for example {@code ()} from {@link #resolveNoArg(String)} - it
	 * matches any descriptor that starts with it, so {@code ()} matches {@code ()D},
	 * {@code ()V} and {@code ()Ljava/lang/String;}, but not {@code (I)D}.</li>
	 * </ul>
	 *
	 * @param descriptor full descriptor of a method of the device, for example {@code ()D}
	 * @param expected full descriptor or parameter part, for example {@code (I)V} or {@code ()}
	 * @return True when the descriptor matches the expected descriptor
	 */
	private static boolean matches(final String descriptor, final String expected) {

		// A full descriptor always ends with the return type, also for a void method, where the
		// return type is "V", for example "()D" or "()V". Thus a full descriptor never ends with
		// ")". An expected descriptor that ends with ")" has only the parameter part, for example
		// "()" from resolveNoArg(). It is a prefix and matches any return type.

		final var isPrefix = expected.endsWith(")");

		if (isPrefix) {
			return descriptor.startsWith(expected);
		} else {
			return Objects.equals(descriptor, expected);
		}
	}

	/**
	 * Finds the method data - its flags and its calls.
	 *
	 * @param ref the method
	 * @return Method data, empty when the type of the method is not in the graph
	 */
	private Optional<MethodData> methodData(final MethodRef ref) {

		final var owner = types.get(ref.owner());

		if (owner == null) {
			return Optional.empty();
		}

		return owner.method(ref.name(), ref.descriptor());
	}

	/**
	 * Builds the chain from the start to the target. It starts with the frame of the target at
	 * the first line of its body. Then it adds the frame of the caller, and follows the previous
	 * frames back until it gets to the start. Each frame goes to the head of the list. The caller
	 * can be the start itself, for example in a cycle {@code a() -> a()}.
	 *
	 * @param previous the frame from which the search reached each visited method
	 * @param from the method where the chain starts
	 * @param caller the frame of the visited method that calls the target, at the line of the call
	 * @param target the method where the chain ends
	 * @return Frames of the chain, the first is {@code from} and the last is {@code target}
	 * @see #findPath(MethodRef, Set)
	 */
	private List<CallFrame> path(
		final Map<MethodRef, CallFrame> previous,
		final MethodRef from,
		final CallFrame caller,
		final MethodRef target) {

		final var line = firstLine(target);
		final var path = new ArrayList<CallFrame>();

		path.add(frame(target, line));

		var current = caller;

		while (true) {

			path.addFirst(current);

			final var method = current.method();
			final var isStart = method.equals(from);

			if (isStart) {
				break;
			}

			current = previous.get(method);
		}

		return List.copyOf(path);
	}

	/**
	 * Reads the bytecode of the types and adds each one to the map of all types. A type whose
	 * class file is not found is skipped.
	 *
	 * @param names binary names of the types, for example {@code com.example.Tank}
	 * @param loader the class loader that can see the class files
	 * @param types the map of all types by internal name, to which this method adds
	 * @return The bytecode of the types found, in the order of the names
	 */
	private static List<ClassBytecode> read(
		final List<String> names,
		final ClassLoader loader,
		final Map<String, ClassBytecode> types) {

		final var found = new ArrayList<ClassBytecode>();

		for (final var name : names) {

			final var internalName = name.replace('.', '/');
			final var bytecode = ClassBytecode.read(internalName, loader);

			// The class file is not found, so the type is not analysed.

			if (bytecode.isEmpty()) {
				continue;
			}

			final var type = bytecode.get();

			found.add(type);
			types.put(internalName, type);
		}

		return List.copyOf(found);
	}
}
