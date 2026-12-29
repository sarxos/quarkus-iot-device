package com.github.sarxos.ha.examples.leakguard;

import static com.github.sarxos.ha.examples.leakguard.LeakGuardMeta.Entities.WATER_SUPPLY;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;
import com.github.sarxos.ha.testkit.RestartProfile;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;


/**
 * The application starts again after a restart. The water supply is {@code @Transient}, so it stays
 * closed, although the broker says that it was open.
 */
@QuarkusTest
@TestProfile(RestartProfile.class)
class LeakGuardRestartTest {

	@Inject
	DeviceProbe<LeakGuard> probe;

	@Test
	void test_waterSupplyStaysClosedAfterRestart() {
		probe
			.restore(WATER_SUPPLY, "ON")
			.expect(WATER_SUPPLY, false);
	}
}
