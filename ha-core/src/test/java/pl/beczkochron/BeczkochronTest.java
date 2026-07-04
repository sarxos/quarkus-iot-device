package pl.beczkochron;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;


class BeczkochronTest {

	private double level;

	private final Beczkochron device = new Beczkochron(new TestConfig(), () -> level);

	@Test
	void pumpTurnsOnAboveUpperLevel() {

		level = 81;
		device.loop();

		assertTrue(device.pump.isOn());
	}

	@Test
	void pumpStaysOffBetweenLevels() {

		level = 50;
		device.loop();

		assertFalse(device.pump.isOn());
	}

	@Test
	void pumpTurnsOffBelowLowerLevel() {

		level = 90;
		device.loop();
		level = 19;
		device.loop();

		assertFalse(device.pump.isOn());
	}

	@Test
	void pumpKeepsRunningBetweenLevels() {

		level = 90;
		device.loop();
		level = 50;
		device.loop();

		assertTrue(device.pump.isOn());
	}

	static class TestConfig implements BeczkochronConfig {

		@Override
		public Mqtt mqtt() {
			return new Mqtt() {

				@Override
				public String host() {
					return "localhost";
				}

				@Override
				public int port() {
					return 1883;
				}

				@Override
				public Optional<String> username() {
					return Optional.empty();
				}

				@Override
				public Optional<String> password() {
					return Optional.empty();
				}
			};
		}

		@Override
		public Device device() {
			return new Device() {

				@Override
				public String id() {
					return "test";
				}

				@Override
				public String name() {
					return "Test";
				}
			};
		}

		@Override
		public int upperLevel() {
			return 80;
		}

		@Override
		public int lowerLevel() {
			return 20;
		}

		@Override
		public int maxPumpTime() {
			return 300;
		}
	}
}
