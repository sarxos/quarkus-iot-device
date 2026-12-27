package com.github.sarxos.ha.deployment.utils;

import static com.github.sarxos.ha.deployment.utils.TypeUtils.boxed;
import static com.github.sarxos.ha.deployment.utils.TypeUtils.isPrimitive;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.jboss.jandex.DotName;
import org.jboss.jandex.Index;
import org.jboss.jandex.MethodInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;


/**
 * Only a primitive type has another, boxed type. An array of primitives is not primitive.
 */
class TypeUtilsTest {

	/**
	 * A method with a primitive parameter, a class and an array.
	 */
	interface Sample {

		void method(double primitive, Double object, double[] array);
	}

	private static MethodInfo method;

	@BeforeAll
	static void createIndex() throws IOException {
		method = Index
			.of(Sample.class)
			.getClassByName(Sample.class)
			.firstMethod("method");
	}

	@Test
	void test_acceptsOnlyPrimitiveParameter() {

		final var parameters = method.parameters();

		assertThat(isPrimitive(parameters.get(0))).isTrue();
		assertThat(isPrimitive(parameters.get(1))).isFalse();
		assertThat(isPrimitive(parameters.get(2))).isFalse();
	}

	@Test
	void test_boxesOnlyPrimitiveType() {

		final var types = method.parameterTypes();

		assertThat(boxed(types.get(0)).name()).isEqualTo(DotName.createSimple(Double.class));
		assertThat(boxed(types.get(1))).isSameAs(types.get(1));
		assertThat(boxed(types.get(2))).isSameAs(types.get(2));
	}
}
