package com.github.sarxos.ha.runtime;

import static java.util.stream.Collectors.toSet;

import java.util.Optional;
import java.util.Set;

import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.Units;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.quarkus.runtime.configuration.TrimmedStringConverter;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithConverter;


/**
 * Settings of the checks that the build does on the device model, so a change needs a new build.
 * <p>
 * The phase is build time with a value fixed at runtime, for the same reason as in
 * {@link PanelConfig}.
 */
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
@ConfigMapping(prefix = "quarkus.iot-device.model")
public interface ModelConfig {

	/**
	 * Name of the property with units that the build accepts in addition to the known ones.
	 */
	String NON_STANDARD_UNITS = "quarkus.iot-device.model.non-standard-units";

	/**
	 * Units that the build accepts for every device class, in addition to the ones listed in
	 * {@link SensorDeviceClass}. The units are separated with commas, for example
	 * {@code quarkus.iot-device.model.non-standard-units=furlong, fl. dr.}
	 * <p>
	 * Use it when Home Assistant already knows a unit, but this version of the extension does not.
	 * The build does not check these units, so Home Assistant refuses the entity when it does not
	 * know the unit either.
	 *
	 * @return Additional units without white space around them, empty when none
	 */
	Optional<Set<@WithConverter(TrimmedStringConverter.class) String>> nonStandardUnits();

	/**
	 * Returns the units from {@link #nonStandardUnits()} in the form that Home Assistant has, see
	 * {@link Units#normalize(String)}. It is not a property. It only reads the one above.
	 *
	 * @return Normalized units, an empty set when none
	 */
	default Set<String> nonStandardUnitsNormalized() {
		return nonStandardUnits()
			.orElseGet(Set::of)
			.stream()
			.map(Units::normalize)
			.collect(toSet());
	}
}
