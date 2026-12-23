package com.github.sarxos.ha.deployment;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;

import com.github.sarxos.ha.deployment.callgraph.CallFrame;
import com.github.sarxos.ha.deployment.callgraph.CallGraph;
import com.github.sarxos.ha.deployment.callgraph.MethodRef;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.errors.SensorCycleException;
import com.github.sarxos.ha.runtime.SensorMethodInterceptor;


/**
 * Rules for sensor methods that need the bytecode of the device. The rules see calls through other
 * methods of the device, in lambdas and in mixins:
 * <ul>
 * <li>two sensor methods, computed or sampling, must not call each other.</li>
 * </ul>
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SensorMethodRules {

	/**
	 * Prefix of each step of a chain of calls, the same as in a stack trace.
	 */
	private static final String FRAME_PREFIX = "\tat ";

	/**
	 * Utility class with static rules only, never instantiated.
	 */
	private SensorMethodRules() {
		// Only rules here, nothing to create.
	}

	/**
	 * Checks the calls of all sensor methods. The bytecode of a device is read once.
	 *
	 * @param index the index of the application
	 * @param computed the computed sensors of all devices
	 * @param sampling the sampling sensors of all devices
	 * @param loader the class loader that can see the class files of the devices
	 * @return One error per cycle of sensor methods
	 */
	static List<ModelException> check(
		final IndexView index,
		final List<ComputedSensorBuildItem> computed,
		final List<SamplingSensorBuildItem> sampling,
		final ClassLoader loader) {

		final var computedByDevice = computed
			.stream()
			.collect(groupingBy(SensorMethodRules::deviceName));
		final var samplingByDevice = sampling
			.stream()
			.collect(groupingBy(SensorMethodRules::deviceName));

		// Names of all devices with sensor methods. A device can have only computed or only
		// sampling sensors.

		final var devices = new LinkedHashSet<DotName>();

		devices.addAll(computedByDevice.keySet());
		devices.addAll(samplingByDevice.keySet());

		final var problems = new ArrayList<ModelException>();

		for (final var device : devices) {

			final var sensors = computedByDevice.getOrDefault(device, List.of());
			final var samplers = samplingByDevice.getOrDefault(device, List.of());
			final var type = index.getClassByName(device);
			final var graph = graph(index, type, loader);
			final var cycles = checkCycles(graph, sensors, samplers);

			problems.addAll(cycles);
		}

		return List.copyOf(problems);
	}

	/**
	 * Checks that no two sensor methods of the device read each other. A call of a sensor method
	 * returns the value of its entity, see {@link SensorMethodInterceptor}. A sensor method that
	 * calls itself therefore gets its previous value, and that is no error. Two sensor methods that call each
	 * other are a cycle of reads: each new value of one computes the other again. Each cycle gives
	 * one error, for the first sensor method in it.
	 *
	 * @param graph the call graph of the device
	 * @param sensors the computed sensors of the device
	 * @param samplers the sampling sensors of the device
	 * @return One error per cycle
	 * @see CallGraph#findPath(MethodRef, Set)
	 */
	private static List<ModelException> checkCycles(
		final CallGraph graph,
		final List<ComputedSensorBuildItem> sensors,
		final List<SamplingSensorBuildItem> samplers) {

		final var computedMethods = sensors.stream()
			.map(ComputedSensorBuildItem::method);

		final var samplingMethods = samplers.stream()
			.map(SamplingSensorBuildItem::method);

		final var methods = Stream
			.concat(computedMethods, samplingMethods)
			.toList();

		// The methods the device runs, in the order of the sensors. The device has no body for a
		// method without a ref, so the method calls nothing.

		final var refs = methods
			.stream()
			.map(method -> graph.resolveNoArg(method.name()))
			.toList();

		// Methods of the cycles already reported, so a cycle through many sensor methods gives
		// one error.

		final var reported = new HashSet<MethodRef>();
		final var problems = new ArrayList<ModelException>();

		for (var i = 0; i < methods.size(); i++) {
			for (var j = i + 1; j < methods.size(); j++) {

				final var first = refs.get(i);
				final var second = refs.get(j);

				// A method without a body in the device calls nothing, so it is in no cycle.

				if (first.isEmpty() || second.isEmpty()) {
					continue;
				}

				final var firstRef = first.get();
				final var secondRef = second.get();
				final var isFirstReported = reported.contains(firstRef);
				final var isSecondReported = reported.contains(secondRef);

				if (isFirstReported && isSecondReported) {
					continue;
				}

				final var cycle = findCycle(graph, firstRef, secondRef);

				if (cycle.isEmpty()) {
					continue;
				}

				final var path = cycle.get();
				final var sensor = methods.get(i);
				final var chain = chain(path);

				path
					.stream()
					.map(CallFrame::method)
					.forEach(reported::add);

				problems.add(SensorCycleException.of(sensor, chain));
			}
		}

		return List.copyOf(problems);
	}

	/**
	 * Finds a cycle through two sensor methods - a chain of calls from the first to the second,
	 * and back. The first and the last frame is the first method, for example {@code [a, b, a]}.
	 *
	 * @param graph the call graph of the device
	 * @param first the first sensor method
	 * @param second the second sensor method
	 * @return The steps of the cycle, empty when one method does not reach the other
	 * @see CallGraph#findPath(MethodRef, Set)
	 */
	private static Optional<List<CallFrame>> findCycle(
		final CallGraph graph,
		final MethodRef first,
		final MethodRef second) {

		final var there = graph.findPath(first, Set.of(second));
		final var back = graph.findPath(second, Set.of(first));

		if (there.isEmpty() || back.isEmpty()) {
			return Optional.empty();
		}

		// The last frame of the way there is the first frame of the way back, the second method.

		final var path = new ArrayList<CallFrame>(there.get());

		path.removeLast();
		path.addAll(back.get());

		return Optional.of(List.copyOf(path));
	}

	/**
	 * Describes a chain of calls for messages, one step per line, like the frames of a stack
	 * trace. The first line is the sensor method, for example:
	 *
	 * <pre>
	 * 	at com.example.Tank.volume(Tank.java:42)
	 * 	at com.example.Tank.level(Tank.java:37)
	 * </pre>
	 *
	 * The IDE shows each line as a link to the code.
	 *
	 * @param path the steps of the chain, in the order of the calls
	 * @return Chain of calls, one indented line per step
	 */
	private static String chain(final List<CallFrame> path) {
		return path
			.stream()
			.map(CallFrame::describe)
			.map(frame -> FRAME_PREFIX + frame)
			.collect(joining("\n"));
	}

	/**
	 * Reads the call graph of the device.
	 *
	 * @param index the index of the application
	 * @param type the device class
	 * @param loader the class loader that can see the class files of the device
	 * @return Call graph of the device class, its superclasses and its interfaces
	 * @see DeviceHierarchy#of(IndexView, ClassInfo)
	 */
	private static CallGraph graph(
		final IndexView index,
		final ClassInfo type,
		final ClassLoader loader) {

		final var hierarchy = DeviceHierarchy.of(index, type);
		final var classNames = names(hierarchy.classes());
		final var interfaceNames = names(hierarchy.interfaces());

		return CallGraph.of(classNames, interfaceNames, loader);
	}

	/**
	 * Returns the names of the types.
	 *
	 * @param types the types from the index
	 * @return Binary names, for example {@code com.example.Tank}
	 */
	private static List<String> names(final List<ClassInfo> types) {
		return types
			.stream()
			.map(ClassInfo::name)
			.map(DotName::toString)
			.toList();
	}

	/**
	 * Returns the name of the device class that owns the computed sensor.
	 *
	 * @param sensor the computed sensor
	 * @return Name of the device class
	 */
	private static DotName deviceName(final ComputedSensorBuildItem sensor) {
		return deviceName(sensor.entity());
	}

	/**
	 * Returns the name of the device class that owns the sampling sensor.
	 *
	 * @param sensor the sampling sensor
	 * @return Name of the device class
	 */
	private static DotName deviceName(final SamplingSensorBuildItem sensor) {
		return deviceName(sensor.entity());
	}

	/**
	 * Returns the name of the device class that owns the entity.
	 *
	 * @param entity the entity
	 * @return Name of the device class
	 */
	private static DotName deviceName(final EntityBuildItem entity) {
		return entity
			.device()
			.type()
			.name();
	}
}
