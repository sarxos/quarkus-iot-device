package com.github.sarxos.ha.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.runtime.RestoreProtocol.EarlyValue;


/**
 * Unit tests of {@link RestoreProtocol}, without Quarkus. In the same package as the protocol,
 * because the protocol is package-private.
 */
class RestoreProtocolTest {

	private static final Instant START = Instant.parse("2026-12-13T12:00:00Z");
	private static final Instant DEADLINE = START.plusSeconds(3);

	private static final EntityAddress ECO = new EntityAddress("boiler", "eco_temperature");
	private static final EntityAddress COMFORT = new EntityAddress("boiler", "comfort_temperature");

	private final RestoreProtocol protocol = new RestoreProtocol();

	@Test
	void test_keepsValuesThatComeBeforeStart() {

		protocol.keep(ECO, "16");
		protocol.keep(COMFORT, "24");

		assertThat(protocol.isStarted()).isFalse();
		assertThat(protocol.takeEarly()).containsExactly(
			new EarlyValue(ECO, "16"),
			new EarlyValue(COMFORT, "24"));
		assertThat(protocol.takeEarly()).isEmpty();
	}

	@Test
	void test_skipEndsRestoreWithoutStart() {

		protocol.keep(ECO, "16");
		protocol.skip();

		assertThat(protocol.isEnded()).isTrue();
		assertThat(protocol.takeEarly()).isEmpty();
		assertThat(protocol.isOver(START)).isFalse();
	}

	@Test
	void test_isOverFromDeadlineUntilEnd() {

		assertThat(protocol.isOver(DEADLINE)).isFalse();

		protocol.initiate(List.of(), DEADLINE);

		assertThat(protocol.isStarted()).isTrue();
		assertThat(protocol.isOver(START)).isFalse();
		assertThat(protocol.isOver(DEADLINE)).isTrue();
		assertThat(protocol.isEnded()).isFalse();

		protocol.end(DEADLINE);

		assertThat(protocol.isEnded()).isTrue();
		assertThat(protocol.isOver(DEADLINE.plusSeconds(1))).isFalse();
	}
}
