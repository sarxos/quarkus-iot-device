package pl.beczkochron;

/**
 * Source of the liquid level.
 *
 * @author Bartosz Firyn (sarxos)
 */
public interface LevelSensor {

	/**
	 * @return The level in cm
	 */
	double read();
}
