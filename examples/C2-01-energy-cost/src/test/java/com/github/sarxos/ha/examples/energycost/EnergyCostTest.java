package com.github.sarxos.ha.examples.energycost;

import static com.github.sarxos.ha.examples.energycost.EnergyCostMeta.Entities.ENERGY_PRICE;
import static com.github.sarxos.ha.examples.energycost.EnergyCostMeta.Entities.HOURS_PER_DAY;
import static com.github.sarxos.ha.examples.energycost.EnergyCostMeta.Entities.MONTHLY_COST;
import static com.github.sarxos.ha.examples.energycost.EnergyCostMeta.Entities.POWER;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The cost follows each of the three numbers at once. No test moves the time, because a computed
 * sensor does not wait for a tick.
 */
@QuarkusTest
class EnergyCostTest {

	@Inject
	DeviceProbe<EnergyCost> probe;

	/**
	 * Sets a thing of 100 W that works 8 hours a day. That is 24 kWh in 30 days.
	 */
	@BeforeEach
	void reset() {
		probe
			.accept(POWER, "100")
			.accept(HOURS_PER_DAY, "8")
			.accept(ENERGY_PRICE, "0.30")
			.expect(MONTHLY_COST, 7.2);
	}

	@Test
	void test_costFollowsPower() {
		probe
			.accept(POWER, "200")
			.expect(MONTHLY_COST, 14.4);
	}

	@Test
	void test_costFollowsHours() {
		probe
			.accept(HOURS_PER_DAY, "0")
			.expect(MONTHLY_COST, 0);
	}

	@Test
	void test_costFollowsPrice() {
		probe
			.accept(ENERGY_PRICE, "0.33")
			.expect(MONTHLY_COST, 7.92);
	}

	@Test
	void test_refusesCommandToCost() {
		probe
			.reject(MONTHLY_COST, "1")
			.expect(MONTHLY_COST, 7.2);
	}
}
