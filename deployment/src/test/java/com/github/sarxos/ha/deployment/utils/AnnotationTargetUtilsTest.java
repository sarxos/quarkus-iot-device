package com.github.sarxos.ha.deployment.utils;

import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.getDeclaringClass;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.getMemberName;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.getMethodReturnType;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.isField;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.isMethod;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.isMethodParameter;
import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.isType;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;

import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.Index;
import org.jboss.jandex.MethodParameterInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;


/**
 * Each predicate accepts one sort of element, and the names come only from members of a class.
 */
class AnnotationTargetUtilsTest {

	/**
	 * A class with one element of each sort.
	 */
	static class Sample {

		int field;

		String method(final int parameter) {
			return String.valueOf(parameter);
		}
	}

	private static ClassInfo type;
	private static AnnotationTarget field;
	private static AnnotationTarget method;
	private static AnnotationTarget parameter;

	@BeforeAll
	static void createTargets() throws IOException {

		final var index = Index.of(Sample.class);

		type = index.getClassByName(Sample.class);
		field = type.field("field");
		method = type.firstMethod("method");
		parameter = MethodParameterInfo.create(type.firstMethod("method"), (short) 0);
	}

	@Test
	void test_acceptsOnlyField() {
		assertThat(isField(field)).isTrue();
		assertThat(isField(method)).isFalse();
		assertThat(isField(parameter)).isFalse();
		assertThat(isField(type)).isFalse();
	}

	@Test
	void test_acceptsOnlyMethod() {
		assertThat(isMethod(field)).isFalse();
		assertThat(isMethod(method)).isTrue();
		assertThat(isMethod(parameter)).isFalse();
		assertThat(isMethod(type)).isFalse();
	}

	@Test
	void test_acceptsOnlyMethodParameter() {
		assertThat(isMethodParameter(field)).isFalse();
		assertThat(isMethodParameter(method)).isFalse();
		assertThat(isMethodParameter(parameter)).isTrue();
		assertThat(isMethodParameter(type)).isFalse();
	}

	@Test
	void test_acceptsOnlyType() {
		assertThat(isType(field)).isFalse();
		assertThat(isType(method)).isFalse();
		assertThat(isType(parameter)).isFalse();
		assertThat(isType(type)).isTrue();
	}

	@Test
	void test_returnsReturnTypeOfMethod() {
		assertThat(getMethodReturnType(method)).isEqualTo(DotName.STRING_NAME);
	}

	@Test
	void test_returnsNameOfMember() {
		assertThat(getMemberName(field)).isEqualTo("field");
		assertThat(getMemberName(method)).isEqualTo("method");
	}

	@Test
	void test_returnsDeclaringClassOfMember() {
		assertThat(getDeclaringClass(field)).isSameAs(type);
		assertThat(getDeclaringClass(method)).isSameAs(type);
	}

	@Test
	void test_rejectsElementThatIsNoMember() {
		assertThatThrownBy(() -> getMemberName(type)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> getDeclaringClass(type)).isInstanceOf(IllegalArgumentException.class);
	}
}
