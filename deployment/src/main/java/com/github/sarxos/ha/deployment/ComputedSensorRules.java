package com.github.sarxos.ha.deployment;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.deployment.callgraph.CallGraph;
import com.github.sarxos.ha.deployment.callgraph.MethodRef;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.errors.SamplingCallException;


/**
 * Rules for computed sensors that need the bytecode of the device. A computed sensor must not call
 * a sampling sensor method, directly, through other methods of the device or in a lambda.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ComputedSensorRules {

	/**
	 * Utility class with static rules only, never instantiated.
	 */
	private ComputedSensorRules() {
		// Only rules here, nothing to create.
	}

	/**
	 * Checks the calls of all computed sensors.
	 *
	 * @param index the index of the application
	 * @param computed the computed sensors of all devices
	 * @param sampling the sampling sensors of all devices
	 * @param loader the class loader that can see the class files of the devices
	 * @return One error per computed sensor that calls a sampling sensor
	 */
	static List<ModelException> check(
		final IndexView index,
		final List<ComputedSensorBuildItem> computed,
		final List<SamplingSensorBuildItem> sampling,
		final ClassLoader loader) {

		final var computedByDevice = computed
			.stream()
			.collect(groupingBy(ComputedSensorRules::deviceName));
		final var samplingByDevice = sampling
			.stream()
			.collect(groupingBy(ComputedSensorRules::deviceName));
		final var problems = new ArrayList<ModelException>();

		for (final var entry : computedByDevice.entrySet()) {

			final var device = entry.getKey();
			final var sensors = entry.getValue();
			final var samplers = samplingByDevice.getOrDefault(device, List.of());

			// Without sampling sensors there is nothing to call, so the bytecode is not read.

			if (samplers.isEmpty()) {
				continue;
			}

			final var type = index.getClassByName(device);
			final var graph = graph(index, type, loader);
			final var targets = targets(graph, samplers);

			sensors
				.stream()
				.map(sensor -> check(graph, targets, sensor))
				.flatMap(Optional::stream)
				.forEach(problems::add);
		}

		return List.copyOf(problems);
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
	private static Optional<ModelException> check(
		final CallGraph graph,
		final Set<MethodRef> targets,
		final ComputedSensorBuildItem sensor) {

		final var method = sensor.method();

		return graph
			.resolveNoArg(method.name())
			.flatMap(start -> graph.findPath(start, targets))
			.map(path -> error(sensor, path));
	}

	/**
	 * Creates the error for a computed sensor that calls a sampling method.
	 *
	 * @param sensor the computed sensor
	 * @param path the chain of calls, the first is the sensor and the last is the sampling method
	 * @return Error with the sampling method and the chain
	 */
	private static ModelException error(
		final ComputedSensorBuildItem sensor,
		final List<MethodRef> path) {

		final var method = sensor.method();
		final var sampling = path
			.getLast()
			.describe();
		final var chain = path
			.stream()
			.map(MethodRef::describe)
			.collect(joining(" -> "));

		return SamplingCallException.of(method, sampling, chain);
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
