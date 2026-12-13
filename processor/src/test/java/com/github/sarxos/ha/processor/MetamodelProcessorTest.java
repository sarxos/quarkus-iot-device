package com.github.sarxos.ha.processor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;


/**
 * Tests the metamodel processor with real javac and devices that use the API of the extension.
 */
class MetamodelProcessorTest {

	/**
	 * Device with entity fields and an entity method.
	 */
	private static final String TANK = """
		package com.example;

		import com.github.sarxos.ha.api.BinarySensor;
		import com.github.sarxos.ha.api.HaDevice;
		import com.github.sarxos.ha.api.Numeric;
		import com.github.sarxos.ha.api.Sensor;
		import com.github.sarxos.ha.api.State;
		import com.github.sarxos.ha.api.Switch;

		@HaDevice(name = "Tank")
		public class Tank {

			@Sensor(name = "Liquid level")
			State<Double> liquidLevel;

			@Switch(name = "Pump")
			State<Boolean> pump;

			@Numeric(name = "Upper level")
			State<Double> upperLevel;

			@BinarySensor(name = "Overflow")
			State<Boolean> overflow;

			State<Double> notAnEntity;

			@Sensor(name = "Volume")
			double volume() {
				return liquidLevel.get() * 2.5;
			}

			double notAnEntityMethod() {
				return 0;
			}
		}
		""";

	/**
	 * Empty directory for compiled classes and generated sources, new for every test.
	 */
	@TempDir
	Path directory;

	@Test
	void test_generatesSourceOfMetamodel() {

		final var result = Javac.compile(directory, Map.of("com.example.Tank", TANK));

		assertThat(result.errors()).isEmpty();
		assertThat(result.generated("com.example.TankMeta")).isEqualTo("""
			package com.example;

			import javax.annotation.processing.Generated;


			/**
			 * Metamodel for the device {@link Tank}, with the identifiers of its entities.
			 * <p>
			 * The annotation processor generates this class from {@link Tank} when javac
			 * compiles the device. Do not edit this class, because the next compilation overwrites
			 * every change. To change the metamodel, change the device class.
			 *
			 * @see Tank
			 */
			@Generated(
				value = "com.github.sarxos.ha.processor.MetamodelProcessor",
				comments = "Generated from com.example.Tank")
			public final class TankMeta {

				/**
				 * Identifiers of the device entities. Use them in {@code @Entity(...)} and in tests.
				 */
				public static final class Entities {

					/**
					 * Sensor entity, declared by {@link Tank#liquidLevel}.
					 */
					public static final String LIQUID_LEVEL = "liquid_level";

					/**
					 * Switch entity, declared by {@link Tank#pump}.
					 */
					public static final String PUMP = "pump";

					/**
					 * Numeric entity, declared by {@link Tank#upperLevel}.
					 */
					public static final String UPPER_LEVEL = "upper_level";

					/**
					 * Binary sensor entity, declared by {@link Tank#overflow}.
					 */
					public static final String OVERFLOW = "overflow";

					/**
					 * Sensor entity, declared by {@link Tank#volume()}.
					 */
					public static final String VOLUME = "volume";

					private Entities() {
						// Holds constants only, never instantiated.
					}
				}

				private TankMeta() {
					// Holds namespaces only, never instantiated.
				}
			}
			""");
	}

	@Test
	void test_generatesConstantsOfFieldsAndMethods() {

		final var result = Javac.compile(directory, Map.of("com.example.Tank", TANK));
		final var constants = result.constants("com.example.TankMeta$Entities");

		assertThat(result.errors()).isEmpty();
		assertThat(constants).containsOnly(
			entry("LIQUID_LEVEL", "liquid_level"),
			entry("PUMP", "pump"),
			entry("UPPER_LEVEL", "upper_level"),
			entry("OVERFLOW", "overflow"),
			entry("VOLUME", "volume"));
	}

	@Test
	void test_includesEntitiesOfSuperclassesAndMixins() {

		final var base = """
			package com.example;

			import com.github.sarxos.ha.api.Sensor;
			import com.github.sarxos.ha.api.State;

			public abstract class BaseTank {

				@Sensor(name = "Temperature")
				State<Double> temperature;

				@Sensor(name = "Pressure")
				double pressure() {
					return 1;
				}
			}
			""";

		final var mixin = """
			package com.example;

			import com.github.sarxos.ha.api.Sensor;

			public interface Leaking {

				@Sensor(name = "Leak rate")
				default double leakRate() {
					return 0;
				}
			}
			""";

		final var device = """
			package com.example;

			import com.github.sarxos.ha.api.Diagnostics;
			import com.github.sarxos.ha.api.HaDevice;
			import com.github.sarxos.ha.api.Sensor;
			import com.github.sarxos.ha.api.State;

			@HaDevice(name = "Garden tank")
			public class GardenTank extends BaseTank implements Leaking, Diagnostics {

				@Sensor(name = "Level")
				State<Double> level;
			}
			""";

		final var sources = Map.of(
			"com.example.BaseTank", base,
			"com.example.Leaking", mixin,
			"com.example.GardenTank", device);

		final var result = Javac.compile(directory, sources);
		final var constants = result.constants("com.example.GardenTankMeta$Entities");
		final var source = result.generated("com.example.GardenTankMeta");

		assertThat(result.errors()).isEmpty();
		assertThat(source).contains(
			"Sensor entity, declared by {@link GardenTank#level}.",
			"Sensor entity, declared by {@link BaseTank#temperature}.",
			"Sensor entity, declared by {@link Leaking#leakRate()}.",
			"Sensor entity, declared by {@link com.github.sarxos.ha.api.Diagnostics#uptime()}.");
		assertThat(constants).containsOnly(
			entry("LEVEL", "level"),
			entry("TEMPERATURE", "temperature"),
			entry("PRESSURE", "pressure"),
			entry("LEAK_RATE", "leak_rate"),
			entry("UPTIME", "uptime"),
			entry("FREE_MEMORY", "free_memory"));
	}

	@Test
	void test_overriddenMethodGivesOneConstant() {

		final var base = """
			package com.example;

			import com.github.sarxos.ha.api.Sensor;

			public abstract class BaseMeter {

				@Sensor(name = "Power")
				double power() {
					return 1;
				}
			}
			""";

		final var device = """
			package com.example;

			import com.github.sarxos.ha.api.HaDevice;
			import com.github.sarxos.ha.api.Sensor;

			@HaDevice(name = "Meter")
			public class Meter extends BaseMeter {

				@Override
				@Sensor(name = "Power")
				double power() {
					return 2;
				}
			}
			""";

		final var sources = Map.of(
			"com.example.BaseMeter", base,
			"com.example.Meter", device);

		final var result = Javac.compile(directory, sources);
		final var constants = result.constants("com.example.MeterMeta$Entities");

		assertThat(result.errors()).isEmpty();
		assertThat(constants).containsOnly(entry("POWER", "power"));
	}

	@Test
	void test_skipsProducerMethods() {

		final var device = """
			package com.example;

			import com.github.sarxos.ha.api.HaDevice;
			import com.github.sarxos.ha.api.Sensor;
			import com.github.sarxos.ha.api.State;

			import jakarta.enterprise.inject.Produces;

			@HaDevice(name = "Meter")
			public class Meter {

				@Sensor(name = "Power")
				State<Double> power;

				@Produces
				@Sensor(name = "Other")
				State<Double> other() {
					return power;
				}
			}
			""";

		final var result = Javac.compile(directory, Map.of("com.example.Meter", device));
		final var constants = result.constants("com.example.MeterMeta$Entities");

		assertThat(result.errors()).isEmpty();
		assertThat(constants).containsOnly(entry("POWER", "power"));
	}

	@Test
	void test_generatesOneClassPerDevice() {

		final var lampDevice = """
			package com.example.lamp;

			import com.github.sarxos.ha.api.HaDevice;
			import com.github.sarxos.ha.api.State;
			import com.github.sarxos.ha.api.Switch;

			@HaDevice(name = "Lamp")
			public class Lamp {

				@Switch(name = "Lamp")
				State<Boolean> lamp;
			}
			""";

		final var gardenDevice = """
			package com.example.garden;

			import com.github.sarxos.ha.api.HaDevice;
			import com.github.sarxos.ha.api.Sensor;
			import com.github.sarxos.ha.api.State;

			public class Garden {

				@HaDevice(name = "Soil")
				public static class Soil {

					@Sensor(name = "Moisture")
					State<Double> moisture;
				}
			}
			""";

		final var sources = Map.of(
			"com.example.Tank", TANK,
			"com.example.lamp.Lamp", lampDevice,
			"com.example.garden.Garden", gardenDevice);

		final var result = Javac.compile(directory, sources);
		final var tank = result.constants("com.example.TankMeta$Entities");
		final var lamp = result.constants("com.example.lamp.LampMeta$Entities");
		final var soil = result.constants("com.example.garden.GardenSoilMeta$Entities");
		final var soilSource = result.generated("com.example.garden.GardenSoilMeta");

		assertThat(result.errors()).isEmpty();
		assertThat(tank).hasSize(5);
		assertThat(lamp).containsOnly(entry("LAMP", "lamp"));
		assertThat(soil).containsOnly(entry("MOISTURE", "moisture"));
		assertThat(soilSource).contains(
			"Metamodel for the device {@link Garden.Soil}, with the identifiers of its entities.",
			"@see Garden.Soil",
			"comments = \"Generated from com.example.garden.Garden.Soil\")",
			"Sensor entity, declared by {@link Garden.Soil#moisture}.");
	}

	@Test
	void test_generatesMetamodelInUnnamedPackage() {

		final var device = """
			import com.github.sarxos.ha.api.HaDevice;
			import com.github.sarxos.ha.api.Sensor;
			import com.github.sarxos.ha.api.State;

			@HaDevice(name = "Tank")
			public class Tank {

				@Sensor(name = "Level")
				State<Double> level;
			}
			""";

		final var result = Javac.compile(directory, Map.of("Tank", device));
		final var constants = result.constants("TankMeta$Entities");
		final var source = result.generated("TankMeta");

		assertThat(result.errors()).isEmpty();
		assertThat(source).startsWith("\n\nimport javax.annotation.processing.Generated;");
		assertThat(constants).containsOnly(entry("LEVEL", "level"));
	}

	@Test
	void test_constantsCompileInSameRoundAsTheirUsers() {

		final var controller = """
			package com.example;

			import static com.example.TankMeta.Entities.PUMP;

			import com.github.sarxos.ha.api.Changed;
			import com.github.sarxos.ha.api.Entity;

			import jakarta.enterprise.event.Observes;

			public class TankController {

				void onPump(@Observes @Entity(PUMP) Changed<Boolean> change) {
				}

				void onLevel(@Observes @Entity(TankMeta.Entities.LIQUID_LEVEL) Changed<Double> change) {
				}
			}
			""";

		final var sources = Map.of(
			"com.example.Tank", TANK,
			"com.example.TankController", controller);

		final var result = Javac.compile(directory, sources);

		assertThat(result.errors()).isEmpty();
	}
}
