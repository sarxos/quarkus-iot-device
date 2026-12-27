package com.github.sarxos.ha.deployment.utils;

import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isAccessible;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isNoArgMethod;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isNumericEntity;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isReadOnlyEntity;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isReducer;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isReducerKind;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isSensorEntity;
import static com.github.sarxos.ha.runtime.EntityKind.BINARY_SENSOR;
import static com.github.sarxos.ha.runtime.EntityKind.NUMERIC;
import static com.github.sarxos.ha.runtime.EntityKind.REDUCER;
import static com.github.sarxos.ha.runtime.EntityKind.SENSOR;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.Index;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.sarxos.ha.deployment.EntityBuildItem;
import com.github.sarxos.ha.runtime.EntityKind;


/**
 * The predicates of kinds run for every kind, so a new kind of entity is checked here too.
 */
class EntityItemUtilsTest {

	/**
	 * Methods with and without parameters, and with various access.
	 */
	static class Sample {

		double packagePrivate() {
			return 0;
		}

		double withParameter(final int parameter) {
			return parameter;
		}

		@SuppressWarnings("unused")
		private double hidden() {
			return 0;
		}
	}

	private static ClassInfo type;

	@BeforeAll
	static void createIndex() throws IOException {
		type = Index
			.of(Sample.class)
			.getClassByName(Sample.class);
	}

	@ParameterizedTest
	@EnumSource
	void test_matchesKindOfEntity(final EntityKind kind) {

		final var entity = entity("packagePrivate", kind);
		final var isReadOnly = kind == SENSOR || kind == BINARY_SENSOR;

		assertThat(isNumericEntity(entity)).isEqualTo(kind == NUMERIC);
		assertThat(isSensorEntity(entity)).isEqualTo(kind == SENSOR);
		assertThat(isReducer(entity)).isEqualTo(kind == REDUCER);
		assertThat(isReducerKind(kind)).isEqualTo(kind == REDUCER);
		assertThat(isReadOnlyEntity(entity)).isEqualTo(isReadOnly);
	}

	@Test
	void test_checksParametersOfMethod() {
		assertThat(isNoArgMethod(entity("packagePrivate", SENSOR))).isTrue();
		assertThat(isNoArgMethod(entity("withParameter", SENSOR))).isFalse();
	}

	@Test
	void test_checksAccessToMethod() {
		assertThat(isAccessible(entity("packagePrivate", SENSOR))).isTrue();
		assertThat(isAccessible(entity("hidden", SENSOR))).isFalse();
	}

	/**
	 * Creates a method entity. It has no device and no annotation, because the predicates do not
	 * read them.
	 *
	 * @param method name of the method in the sample
	 * @param kind the kind of the entity
	 * @return The entity
	 */
	private static EntityBuildItem entity(final String method, final EntityKind kind) {
		return new EntityBuildItem(null, method, kind, type.firstMethod(method), null, List.of());
	}
}
