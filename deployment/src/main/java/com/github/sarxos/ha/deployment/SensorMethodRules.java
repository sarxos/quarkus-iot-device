package com.github.sarxos.ha.deployment;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toSet;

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
import com.github.sarxos.ha.deployment.errors.SamplingCallException;
import com.github.sarxos.ha.deployment.errors.SensorCycleException;


/**
 * Rules for sensor methods that need the bytecode of the device. The rules see calls through other
 * methods of the device, in lambdas and in mixins:
 * <ul>
 * <li>a computed sensor must not call a sampling sensor method,</li>
 * <li>a sensor method, computed or sampling, must not call itself.</li>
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
	 * Checks the calls of all sensor methods. The bytecode of a device is read once, for both
	 * rules.
	 *
	 * @param index the index of the application
	 * @param computed the computed sensors of all devices
	 * @param sampling the sampling sensors of all devices
	 * @param loader the class loader that can see the class files of the devices
	 * @return One error per computed sensor that calls a sampling sensor, and one per cycle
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
			final var samplingCalls = checkSamplingCalls(graph, sensors, samplers);
			final var cycles = checkCycles(graph, sensors, samplers);

			problems.addAll(samplingCalls);
			problems.addAll(cycles);
		}

		return List.copyOf(problems);
	}

	/**
	 * Checks that no computed sensor of the device calls a sampling sensor method.
	 *
	 * @param graph the call graph of the device
	 * @param sensors the computed sensors of the device
	 * @param samplers the sampling sensors of the device
	 * @return One error per computed sensor that calls a sampling sensor
	 */
	private static List<ModelException> checkSamplingCalls(
		final CallGraph graph,
		final List<ComputedSensorBuildItem> sensors,
		final List<SamplingSensorBuildItem> samplers) {

		final var targets = targets(graph, samplers);

		// Without sampling methods there is nothing to call.

		if (targets.isEmpty()) {
			return List.of();
		}

		return sensors
			.stream()
			.map(sensor -> checkSamplingCalls(graph, targets, sensor))
			.flatMap(Optional::stream)
			.toList();
	}

	/**
	 * Checks one computed sensor. It finds the method the device runs for the sensor, and
	 * searches a chain of calls from it to a sampling method.
	 *
	 * @param graph the call graph of the device
	 * @param targets the sampling methods the device runs
	 * @param sensor the computed sensor
	 * @return The error, empty when the sensor calls no sampling method
	 * @see CallGraph#findPath(MethodRef, Set)
	 */
	private static Optional<ModelException> checkSamplingCalls(
		final CallGraph graph,
		final Set<MethodRef> targets,
		final ComputedSensorBuildItem sensor) {

		final var method = sensor.method();

		return graph
			.resolveNoArg(method.name())
			.flatMap(start -> graph.findPath(start, targets))
			.map(path -> samplingCallError(method, path));
	}

	/**
	 * Creates the error for a computed sensor that calls a sampling method.
	 *
	 * @param method the computed sensor method
	 * @param path the chain of calls, the first is the sensor and the last is the sampling method
	 * @return Error with the sampling method and the chain
	 */
	private static ModelException samplingCallError(
		final MethodInfo method,
		final List<CallFrame> path) {

		final var sampling = path
			.getLast()
			.method()
			.describe();
		final var chain = chain(path);

		return SamplingCallException.of(method, sampling, chain);
	}

	/**
	 * Checks that no sensor method of the device, computed or sampling, calls itself. Each cycle
	 * gives one error. When two sensor methods call each other, for example
	 * {@code a() -> b() -> a()}, only the first of them gets the error.
	 *
	 * @param graph the call graph of the device
	 * @param sensors the computed sensors of the device
	 * @param samplers the sampling sensors of the device
	 * @return One error per cycle
	 * @see CallGraph#findCycle(MethodRef)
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

		// Methods of the cycles already reported, so a cycle through many sensor methods gives
		// one error.

		final var reported = new HashSet<MethodRef>();
		final var problems = new ArrayList<ModelException>();

		for (final var method : methods) {

			final var start = graph.resolveNoArg(method.name());

			// The device has no body for the method, so the method calls nothing.

			if (start.isEmpty()) {
				continue;
			}

			final var isReported = reported.contains(start.get());

			if (isReported) {
				continue;
			}

			final var cycle = graph.findCycle(start.get());

			if (cycle.isEmpty()) {
				continue;
			}

			final var path = cycle.get();
			final var chain = chain(path);

			path
				.stream()
				.map(CallFrame::method)
				.forEach(reported::add);

			problems.add(SensorCycleException.of(method, chain));
		}

		return List.copyOf(problems);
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
	 * Finds the sampling methods the device runs. A sampling method overridden in the device
	 * class gives the override, because the framework calls the device bean.
	 *
	 * @param graph the call graph of the device
	 * @param samplers the sampling sensors of the device
	 * @return Sampling methods with a body
	 */
	private static Set<MethodRef> targets(
		final CallGraph graph,
		final List<SamplingSensorBuildItem> samplers) {
		return samplers
			.stream()
			.map(SamplingSensorBuildItem::method)
			.map(method -> graph.resolveNoArg(method.name()))
			.flatMap(Optional::stream)
			.collect(toSet());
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
