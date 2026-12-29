package com.github.sarxos.ha.examples.solarhome;

import static com.github.sarxos.ha.examples.solarhome.battery.HomeBatteryMeta.Entities.CHARGE;
import static com.github.sarxos.ha.examples.solarhome.battery.HomeBatteryMeta.Entities.NIGHT_RESERVE;
import static com.github.sarxos.ha.examples.solarhome.heater.WaterHeaterMeta.Entities.HEATING;
import static com.github.sarxos.ha.examples.solarhome.heater.WaterHeaterMeta.Entities.SURPLUS;
import static com.github.sarxos.ha.examples.solarhome.heater.WaterHeaterMeta.Entities.TARGET_TEMPERATURE;
import static com.github.sarxos.ha.examples.solarhome.heater.WaterHeaterMeta.Entities.WATER_TEMPERATURE;
import static com.github.sarxos.ha.examples.solarhome.panels.SolarPanelsMeta.Entities.POWER;
import static java.time.Duration.ofMinutes;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.examples.solarhome.battery.HomeBattery;
import com.github.sarxos.ha.examples.solarhome.heater.BoilerSim;
import com.github.sarxos.ha.examples.solarhome.heater.WaterHeater;
import com.github.sarxos.ha.examples.solarhome.panels.SolarPanels;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The three devices together. The test changes the sun and the battery, and checks what the water
 * heater does. The house itself always takes 300 W.
 */
@QuarkusTest
class SolarHomeTest {

	/**
	 * The longest sampling period of the devices. After it every device has seen the others.
	 */
	private static final long PERIOD_SECONDS = 5;

	@Inject
	DeviceProbe<SolarPanels> panels;

	@Inject
	DeviceProbe<HomeBattery> battery;

	@Inject
	DeviceProbe<WaterHeater> heater;

	@Inject
	BoilerSim boiler;

	/**
	 * Begins at night, with cold water and a battery that has more than the reserve.
	 */
	@BeforeEach
	void reset() {

		panels.hold(POWER, 0.0);

		battery
			.accept(NIGHT_RESERVE, "60")
			.hold(CHARGE, 80.0);

		heater
			.accept(TARGET_TEMPERATURE, "55")
			.hold(WATER_TEMPERATURE, 45.0)
			.advance(ofMinutes(1))
			.advance(ofSeconds(PERIOD_SECONDS))
			.expect(HEATING, false);
	}

	@AfterEach
	void releaseSensors() {
		panels.release(POWER);
		battery.release(CHARGE);
		heater.release(WATER_TEMPERATURE);
	}

	@Test
	void test_heatsWaterWithSurplus() {

		panels.hold(POWER, 3000.0);

		heater
			.advance(ofSeconds(PERIOD_SECONDS))
			.expect(SURPLUS, 2700)
			.expect(HEATING, true);

		assertThat(boiler.isOn()).isTrue();
	}

	@Test
	void test_batteryGoesFirst() {

		panels.hold(POWER, 3000.0);
		battery.hold(CHARGE, 40.0);

		heater
			.advance(ofSeconds(PERIOD_SECONDS))
			.expect(SURPLUS, 0)
			.expect(HEATING, false);

		battery.hold(CHARGE, 60.0);

		heater
			.advance(ofSeconds(PERIOD_SECONDS))
			.expect(HEATING, true);
	}

	@Test
	void test_smallSunIsNotEnough() {

		panels.hold(POWER, 2000.0);

		heater
			.advance(ofSeconds(PERIOD_SECONDS))
			.expect(SURPLUS, 1700)
			.expect(HEATING, false);
	}

	@Test
	void test_stopsWhenWaterIsHot() {

		panels.hold(POWER, 3000.0);

		heater
			.advance(ofSeconds(PERIOD_SECONDS))
			.expect(HEATING, true)
			.hold(WATER_TEMPERATURE, 55.0)
			.expect(HEATING, false);

		assertThat(boiler.isOn()).isFalse();
	}

	@Test
	void test_smallCloudDoesNotStopHeater() {

		panels.hold(POWER, 3000.0);

		heater
			.advance(ofSeconds(PERIOD_SECONDS))
			.expect(HEATING, true);

		panels.hold(POWER, 500.0);

		heater
			.advance(ofSeconds(30))
			.expect(HEATING, true)
			.advance(ofSeconds(30))
			.expect(HEATING, false);
	}
}
