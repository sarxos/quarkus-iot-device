package com.github.sarxos.ha.deployment;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;


/**
 * The types of a device - the device class, its superclasses and the interfaces these classes
 * implement (mixins). Only types in the index are included.
 *
 * @param classes the device class and all its superclasses, the device class first
 * @param interfaces all interfaces the classes implement, also through other interfaces
 * @author Bartosz Firyn (sarxos)
 */
record DeviceHierarchy(List<ClassInfo> classes, List<ClassInfo> interfaces) {

	/**
	 * Finds the types of a device.
	 *
	 * @param index the index of the application
	 * @param type the device class
	 * @return The classes and interfaces of the device
	 */
	static DeviceHierarchy of(final IndexView index, final ClassInfo type) {

		final var classes = classes(index, type);
		final var interfaces = interfaces(index, classes);

		return new DeviceHierarchy(classes, interfaces);
	}

	/**
	 * Returns the device class and all its superclasses, the device class first. The search
	 * stops at the first superclass outside the index, for example {@link Object}.
	 *
	 * @param index the index of the application
	 * @param type the device class
	 * @return The device class and its superclasses
	 */
	private static List<ClassInfo> classes(final IndexView index, final ClassInfo type) {

		final var classes = new ArrayList<ClassInfo>();

		var current = type;

		while (current != null) {
			classes.add(current);
			current = index.getClassByName(current.superName());
		}

		return List.copyOf(classes);
	}

	/**
	 * Returns all interfaces the classes implement, also through other interfaces. Each interface
	 * comes once, in the order it is found. Interfaces outside the index are skipped.
	 *
	 * @param index the index of the application
	 * @param classes the device class and its superclasses
	 * @return The interfaces of the classes
	 */
	private static List<ClassInfo> interfaces(final IndexView index, final List<ClassInfo> classes) {

		final var found = new ArrayList<ClassInfo>();
		final var pending = new ArrayDeque<DotName>();

		// Names already visited, so an interface reached in two ways is read once.

		final var visited = new HashSet<DotName>();

		classes
			.stream()
			.map(ClassInfo::interfaceNames)
			.forEach(pending::addAll);

		while (!pending.isEmpty()) {

			final var name = pending.poll();
			final var first = visited.add(name);

			if (!first) {
				continue;
			}

			final var type = index.getClassByName(name);

			// The interface is missing when it comes from a library outside the index, for
			// example java.io.Serializable.

			if (type == null) {
				continue;
			}

			found.add(type);
			pending.addAll(type.interfaceNames());
		}

		return List.copyOf(found);
	}
}
