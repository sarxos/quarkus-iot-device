package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.EntityKind.NUMERIC;
import static com.github.sarxos.ha.runtime.EntityKind.REDUCER;
import static com.github.sarxos.ha.runtime.EntityKind.SENSOR;
import static com.github.sarxos.ha.runtime.EntityKind.SWITCH;
import static com.github.sarxos.ha.utils.EntityUtils.isNumericEntity;
import static com.github.sarxos.ha.utils.EntityUtils.isPersistentEntity;
import static com.github.sarxos.ha.utils.EntityUtils.isReducerEntity;
import static com.github.sarxos.ha.utils.EntityUtils.isSamplingEntity;
import static com.github.sarxos.ha.utils.EntityUtils.isWritableEntity;
import static java.time.Instant.EPOCH;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.sarxos.ha.utils.EntityUtils;


/**
 * Unit tests of {@link EntityUtils}. In the same package as {@link EntityState}, because its
 * constructor is package-private.
 */
class EntityUtilsTest {

	private static final Reduction REDUCTION = new Reduction(Object.class, List.of(), List.of());

	@ParameterizedTest
	@EnumSource
	void test_matchesKindOfEntity(final EntityKind kind) {

		final var descriptor = EntityDescriptor
			.builder()
			.kind(kind)
			.build();
		final var entity = entity(descriptor);
		final var isWritable = kind == SWITCH || kind == NUMERIC;

		assertThat(isNumericEntity(descriptor)).isEqualTo(kind == NUMERIC);
		assertThat(isNumericEntity(entity)).isEqualTo(kind == NUMERIC);
		assertThat(isWritableEntity(descriptor)).isEqualTo(isWritable);
		assertThat(isWritableEntity(entity)).isEqualTo(isWritable);
	}

	@Test
	void test_findsPersistentEntity() {

		final var persistent = EntityDescriptor
			.builder()
			.persistent(true)
			.build();
		final var other = EntityDescriptor
			.builder()
			.build();

		assertThat(isPersistentEntity(entity(persistent))).isTrue();
		assertThat(isPersistentEntity(entity(other))).isFalse();
	}

	@Test
	void test_findsStateOfReducer() {

		final var state = EntityDescriptor
			.builder()
			.kind(REDUCER)
			.reduction(REDUCTION)
			.build();
		final var when = EntityDescriptor
			.builder()
			.kind(SWITCH)
			.when(Object.class)
			.build();
		final var other = EntityDescriptor
			.builder()
			.kind(SENSOR)
			.build();

		assertThat(isReducerEntity(entity(state))).isTrue();
		assertThat(isReducerEntity(entity(when))).isFalse();
		assertThat(isReducerEntity(entity(other))).isFalse();
	}

	@Test
	void test_findsEntitiesReadFromSource() {

		final var sampled = EntityDescriptor
			.builder()
			.kind(SENSOR)
			.every(Duration.ofSeconds(1))
			.build();
		final var other = EntityDescriptor
			.builder()
			.kind(SENSOR)
			.build();

		assertThat(isSamplingEntity(entity(sampled))).isTrue();
		assertThat(isSamplingEntity(entity(other))).isFalse();
	}

	/**
	 * Creates an entity without a registry, because the predicates read only the descriptor.
	 *
	 * @param descriptor the descriptor
	 * @return The entity
	 */
	private static EntityState<?> entity(final EntityDescriptor descriptor) {
		return new EntityState<>(descriptor, null, null, null, () -> EPOCH);
	}
}
