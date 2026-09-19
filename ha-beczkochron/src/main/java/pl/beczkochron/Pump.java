package pl.beczkochron;

import java.time.Instant;


/**
 * State of the pump as seen by {@link PumpLogic}.
 *
 * @author Bartosz Firyn (sarxos)
 */
public sealed interface Pump permits Pump.Off, Pump.On, Pump.Tripped {

	/**
	 * Pump stopped.
	 */
	record Off() implements Pump {}

	/**
	 * Pump running.
	 *
	 * @param since when the pump started
	 */
	record On(Instant since) implements Pump {}

	/**
	 * Pump stopped by the safety timeout. Stays stopped, also for manual commands, until the level
	 * drops below the lower threshold.
	 *
	 * @param at when the safety timeout stopped the pump
	 */
	record Tripped(Instant at) implements Pump {}
}
