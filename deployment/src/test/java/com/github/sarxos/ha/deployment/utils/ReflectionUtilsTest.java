package com.github.sarxos.ha.deployment.utils;

import static com.github.sarxos.ha.deployment.utils.ReflectionUtils.toClassLoadedByName;
import static com.github.sarxos.ha.deployment.utils.ReflectionUtils.toReflectiveReducerStateBuildItem;
import static org.assertj.core.api.Assertions.assertThat;

import org.jboss.jandex.DotName;
import org.junit.jupiter.api.Test;


/**
 * A native image gets no more of a class than the framework needs.
 */
class ReflectionUtilsTest {

	private static final DotName TYPE = DotName.createSimple("com.example.Tripped");

	@Test
	void test_registersOnlyNameOfClass() {

		final var item = toClassLoadedByName(TYPE, "Loaded by name");

		assertThat(item.getClassNames()).containsExactly("com.example.Tripped");
		assertThat(item.getReason()).isEqualTo("Loaded by name");
		assertThat(item.isConstructors()).isFalse();
		assertThat(item.isMethods()).isFalse();
		assertThat(item.isFields()).isFalse();
	}

	@Test
	void test_registersStateWithItsMembers() {

		final var item = toReflectiveReducerStateBuildItem(TYPE);

		assertThat(item.getType().name()).isEqualTo(TYPE);
		assertThat(item.getSource()).isEqualTo("Reducer state com.example.Tripped");
		assertThat(item.isConstructors()).isTrue();
		assertThat(item.isMethods()).isTrue();
	}
}
