package com.github.sarxos.ha.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static tools.jackson.databind.PropertyNamingStrategies.SNAKE_CASE;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.json.JsonMapper;


/**
 * A state of a reducer goes to JSON and comes back the same. A change of the record between two
 * versions of the application does not lose the state.
 */
class ReducerStateCodecTest {

	private static final Instant AT = Instant.parse("2026-12-27T10:15:30.123456Z");
	private static final boolean IS_PERSISTENT = true;
	private static final boolean IS_TRANSIENT = false;

	private static final Reduction REDUCTION = new Reduction(
		Off.class,
		List.of(),
		List.of(
			new ReducerState("Off", Off.class, IS_PERSISTENT),
			new ReducerState("Running", Running.class, IS_TRANSIENT),
			new ReducerState("Tripped", Tripped.class, IS_PERSISTENT),
			new ReducerState("Strict", Strict.class, IS_PERSISTENT)));

	private final ReducerStateCodec codec = new ReducerStateCodec();

	/**
	 * Why a pump tripped.
	 */
	enum Reason {

		/**
		 * The pump ran without water.
		 */
		DRY
	}

	/**
	 * The last measurement before the failure.
	 *
	 * @param level the level
	 * @param unit the unit of the level
	 */
	record Reading(double level, String unit) {}

	/**
	 * A state without components.
	 */
	record Off() {}

	/**
	 * A state that does not come back after a restart.
	 *
	 * @param since the time of the start
	 */
	record Running(Instant since) {}

	/**
	 * A state with components of many types, and with methods that look like getters.
	 *
	 * @param at the time of the failure
	 * @param ran how long the pump ran
	 * @param reason the reason of the failure
	 * @param starts how many times the pump started
	 * @param last the last measurement
	 */
	record Tripped(Instant at, Duration ran, Reason reason, int starts, Reading last) {

		/**
		 * Looks like a getter, but is not a component.
		 *
		 * @return Always true
		 */
		public boolean isStopped() {
			return true;
		}

		/**
		 * Looks like a getter, but is not a component.
		 *
		 * @return Always the same text
		 */
		public String getLabel() {
			return "tripped";
		}
	}

	/**
	 * A state that does not accept {@code null}.
	 *
	 * @param at the time, required
	 */
	record Strict(Instant at) {

		Strict {
			Objects.requireNonNull(at, "at is required");
		}
	}

	@BeforeEach
	void createMapper() {
		codec.applicationMapper = JsonMapper
			.builder()
			.build();
		codec.createMapper();
	}

	@Test
	void test_writesNameAndComponents() {

		final var json = codec.write(new Running(AT));

		assertThat(json).isEqualTo("""
			{"state":"Running","attributes":{"since":"2026-12-27T10:15:30.123456Z"}}""");
	}

	@Test
	void test_writesStateWithoutComponents() {
		assertThat(codec.write(new Off())).isEqualTo("""
			{"state":"Off","attributes":{}}""");
	}

	@Test
	void test_bringsBackSameState() {

		final var tripped = new Tripped(AT, Duration.ofMinutes(5), Reason.DRY, 3, new Reading(4.5, "cm"));
		final var json = codec.write(tripped);

		assertThat(json).doesNotContain("stopped", "label");
		assertThat(codec.read(REDUCTION, json)).contains(tripped);
	}

	@Test
	void test_ignoresNamingOfApplicationMapper() {

		final var tripped = new Tripped(AT, null, null, 3, null);
		final var json = codec.write(tripped);

		codec.applicationMapper = JsonMapper
			.builder()
			.propertyNamingStrategy(SNAKE_CASE)
			.build();
		codec.createMapper();

		assertThat(codec.read(REDUCTION, json)).contains(tripped);
	}

	@Test
	void test_givesNullOrZeroToMissingComponents() {

		final var restored = codec.read(REDUCTION, """
			{"state":"Tripped","attributes":{"at":"2026-12-27T10:15:30.123456Z","removed":"value"}}""");

		assertThat(restored).contains(new Tripped(AT, null, null, 0, null));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"{\"state\":\"Tripped\"}",
		"{\"state\":\"Tripped\",\"attributes\":null}",
		"{\"state\":\"Tripped\",\"attributes\":{}}"
	})
	void test_bringsBackStateWithoutAttributes(final String json) {
		assertThat(codec.read(REDUCTION, json)).contains(new Tripped(null, null, null, 0, null));
	}

	@Test
	void test_doesNotBringBackTransientState() {

		final var json = codec.write(new Running(AT));

		assertThat(codec.read(REDUCTION, json)).isEmpty();
	}

	@Test
	void test_refusesUnknownState() {
		assertThatThrownBy(() -> codec.read(REDUCTION, "{\"state\":\"Flooded\"}"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessage("Unknown state Flooded, expected one of [Off, Running, Tripped, Strict]");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "Tripped", "ON", "42", "null", "[]", "{}", "{\"state\":1}", "{\"state\":" })
	void test_refusesTextWithoutState(final String raw) {
		assertThatThrownBy(() -> codec.read(REDUCTION, raw))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessage("Expected JSON with a state but got '%s'".formatted(raw));
	}

	@Test
	void test_refusesComponentsThatRecordDoesNotAccept() {
		assertThatThrownBy(() -> codec.read(REDUCTION, "{\"state\":\"Strict\"}"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("State Strict cannot be created")
			.hasMessageContaining("at is required");
	}
}
