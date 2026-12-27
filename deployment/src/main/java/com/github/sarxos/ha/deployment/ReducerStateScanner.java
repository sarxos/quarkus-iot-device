package com.github.sarxos.ha.deployment;

import static java.util.Comparator.comparing;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;


/**
 * Finds the states of a reducer from the sealed type that the reducer returns. It accepts any
 * type, because it runs before the rules that report a wrong one.
 */
final class ReducerStateScanner {

	private ReducerStateScanner() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Finds the states that can have instances, for example {@code Idle} and {@code Heating} of
	 * {@code Heater}. The index does not keep the order of {@code permits}, so the states are sorted
	 * by name. Thus the messages and the list of values in Home Assistant do not depend on the
	 * build.
	 *
	 * @param index the index of the application
	 * @param stateType the type that the reducer returns
	 * @return The states sorted by name, empty when the type is not sealed
	 */
	static List<ClassInfo> scan(final IndexView index, final DotName stateType) {
		return findSubtypes(index, stateType)
			.stream()
			.map(index::getClassByName)
			.filter(ReducerStateScanner::isConcrete)
			.sorted(comparing(ClassInfo::name))
			.toList();
	}

	/**
	 * Finds all permitted subtypes of a sealed type, and their permitted subtypes when they are
	 * sealed too. Some of them can be interfaces that only group states.
	 *
	 * @param index the index of the application
	 * @param stateType the type that the reducer returns
	 * @return Names of the subtypes, empty when the type is not sealed
	 */
	static Set<DotName> findSubtypes(final IndexView index, final DotName stateType) {

		final var subtypes = new LinkedHashSet<DotName>();

		// Sealed types whose subtypes are not collected yet.

		final var pending = new ArrayDeque<DotName>();

		pending.add(stateType);

		while (!pending.isEmpty()) {

			final var name = pending.poll();

			// A subtype outside the index cannot be checked. The compiler already checked it.

			if (!isSealed(index, name)) {
				continue;
			}

			index
				.getClassByName(name)
				.permittedSubclasses()
				.stream()
				.filter(subtypes::add)
				.forEach(pending::add);
		}

		return subtypes;
	}

	/**
	 * Checks whether a type is sealed. A primitive type, {@code void} or a type outside the index
	 * is not.
	 *
	 * @param index the index of the application
	 * @param type the name of the type
	 * @return True when the index has the type and the type is sealed
	 */
	static boolean isSealed(final IndexView index, final DotName type) {

		final var info = index.getClassByName(type);

		return info != null && info.isSealed();
	}

	/**
	 * Checks whether a class is concrete, so it can have instances. A concrete class is a class
	 * that is not abstract and is not an interface. An abstract class or an interface among the
	 * subtypes only groups other states.
	 *
	 * @param info the class, {@code null} when it is outside the index
	 * @return True for a concrete class, false also for a class outside the index
	 */
	private static boolean isConcrete(final ClassInfo info) {
		return info != null && !info.isInterface() && !info.isAbstract();
	}
}
