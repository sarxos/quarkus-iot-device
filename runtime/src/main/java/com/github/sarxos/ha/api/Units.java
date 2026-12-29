package com.github.sarxos.ha.api;

/**
 * Units that need a name, small checks of units, and the common form of units with the prefix micro.
 */
public final class Units {

	/**
	 * Unit of a value without a unit, for example of an index. It is empty, the same as the default
	 * {@link Sensor#unit()}.
	 */
	static final String NO_UNIT = "";

	/**
	 * Unit of an angle. It is the only unit that Home Assistant accepts for the state class of an
	 * angle.
	 */
	public static final String DEGREE = "°";

	/**
	 * The micro sign, which most keyboards type. It looks the same as {@link #GREEK_MU}.
	 */
	private static final char MICRO_SIGN = '\u00B5';

	/**
	 * The Greek letter mu, which Home Assistant has in its units, for example in the unit of
	 * micrograms.
	 */
	private static final char GREEK_MU = '\u03BC';

	private Units() {
		// Holds constants and static methods only, never instantiated.
	}

	/**
	 * Replaces the micro sign with the Greek letter mu. Both look the same, but they are different
	 * characters. Home Assistant has the Greek letter in all its units, and it corrects the micro
	 * sign only in some of them. For example, it refuses a current in microamperes with the micro
	 * sign. After this change the author of a device can type any of the two characters.
	 *
	 * @param unit the unit, with any of the two characters or without them
	 * @return Unit as Home Assistant has it
	 */
	public static String normalize(final String unit) {
		return unit.replace(MICRO_SIGN, GREEK_MU);
	}

	/**
	 * Checks whether the unit is a degree of an angle. A degree of temperature, for example
	 * {@code °C}, is another unit.
	 *
	 * @param unit the unit, empty when the value has no unit
	 * @return True only for {@link #DEGREE}
	 */
	public static boolean isDegreeUnit(final String unit) {
		return DEGREE.equals(unit);
	}

	/**
	 * Checks whether the state class is the one for angles.
	 *
	 * @param stateClass the state class of a sensor
	 * @return True only for {@link StateClass#MEASUREMENT_ANGLE}
	 */
	public static boolean isAngle(final StateClass stateClass) {
		return stateClass == StateClass.MEASUREMENT_ANGLE;
	}
}
