package com.github.sarxos.ha.deployment.utils;

import static com.github.sarxos.ha.deployment.utils.IndexUtils.findElementsWith;
import static com.github.sarxos.ha.deployment.utils.IndexUtils.findFieldsWith;
import static com.github.sarxos.ha.deployment.utils.IndexUtils.findMethodsWith;
import static com.github.sarxos.ha.deployment.utils.IndexUtils.findTypesWith;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.Index;
import org.jboss.jandex.MethodInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;


/**
 * The search takes only the elements of the requested sort, and each of them once.
 */
class IndexUtilsTest {

	/**
	 * An annotation that can stand on every element of the sample.
	 */
	@interface First {}

	/**
	 * Another such annotation.
	 */
	@interface Second {}

	/**
	 * A type with the annotations on all sorts of elements.
	 */
	@Second
	static class Sample {

		@First
		@Second
		int both;

		@Second
		int second;

		@First
		void method(@Second final int parameter) {
			// Only the annotations matter.
		}
	}

	private static final List<DotName> ANNOTATIONS = List.of(
		DotName.createSimple(First.class),
		DotName.createSimple(Second.class));

	private static Index index;

	@BeforeAll
	static void createIndex() throws IOException {
		index = Index.of(Sample.class);
	}

	@Test
	void test_findsEachFieldOnce() {
		assertThat(findFieldsWith(index, ANNOTATIONS))
			.extracting(FieldInfo::name)
			.containsExactly("both", "second");
	}

	@Test
	void test_findsTypes() {
		assertThat(findTypesWith(index, ANNOTATIONS))
			.extracting(ClassInfo::simpleName)
			.containsExactly("Sample");
	}

	@Test
	void test_findsMethodsWithoutParameters() {
		assertThat(findMethodsWith(index, ANNOTATIONS))
			.extracting(MethodInfo::name)
			.containsExactly("method");
	}

	@Test
	void test_findsElementOncePerAnnotation() {

		// The field "both" comes twice, then the other field, the type, the method and the parameter.

		assertThat(findElementsWith(index, ANNOTATIONS)).hasSize(6);
	}
}
