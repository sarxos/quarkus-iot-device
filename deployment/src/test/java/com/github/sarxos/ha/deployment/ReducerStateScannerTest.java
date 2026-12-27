package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.ReducerStateScanner.findSubtypes;
import static com.github.sarxos.ha.deployment.ReducerStateScanner.scan;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.Index;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;


/**
 * The scanner finds the states also through nested sealed types, and accepts a wrong state type,
 * because the rules report it later.
 */
class ReducerStateScannerTest {

	/**
	 * A sealed state type with a group of states inside.
	 */
	sealed interface Door permits Shut, Open {}

	/**
	 * A state directly under the state type.
	 */
	record Shut() implements Door {}

	/**
	 * A group of states, which has no instances of its own.
	 */
	sealed interface Open extends Door permits Wide, Ajar {}

	/**
	 * A state in the group.
	 */
	record Wide() implements Open {}

	/**
	 * Another state in the group.
	 */
	record Ajar() implements Open {}

	/**
	 * A type that is not sealed.
	 */
	interface Window {}

	private static Index index;

	@BeforeAll
	static void createIndex() throws IOException {
		index = Index.of(Door.class, Shut.class, Open.class, Wide.class, Ajar.class, Window.class);
	}

	@Test
	void test_findsConcreteStatesSortedByName() {

		final var states = scan(index, DotName.createSimple(Door.class));

		assertThat(states)
			.extracting(ClassInfo::simpleName)
			.containsExactly("Ajar", "Shut", "Wide");
	}

	@Test
	void test_findsGroupAmongSubtypes() {

		final var subtypes = findSubtypes(index, DotName.createSimple(Door.class));

		assertThat(subtypes).containsExactlyInAnyOrder(
			DotName.createSimple(Shut.class),
			DotName.createSimple(Open.class),
			DotName.createSimple(Wide.class),
			DotName.createSimple(Ajar.class));
	}

	@Test
	void test_findsNoStatesOfWrongType() {
		assertThat(scan(index, DotName.createSimple(Window.class))).isEmpty();
		assertThat(scan(index, DotName.createSimple(String.class))).isEmpty();
		assertThat(scan(index, DotName.createSimple("void"))).isEmpty();
	}
}
