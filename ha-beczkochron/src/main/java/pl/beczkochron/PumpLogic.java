package pl.beczkochron;

/**
 * Pump rules as pure functions (state reducer). No framework, no clock, no side effects. Every rule
 * is visible here and you can test it as a table of cases.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class PumpLogic {

	private PumpLogic() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Automatic step, on every input change and every tick.
	 *
	 * @param pump current pump state
	 * @param in current inputs
	 * @return Next pump state
	 */
	public static Pump next(final Pump pump, final PumpInputs in) {
		return switch (pump) {
			case Pump.Off off when in.level() > in.upper() -> new Pump.On(in.now());
			case Pump.On on when in.runningTooLong(on.since()) -> new Pump.Tripped(in.now());
			case Pump.On on when in.level() < in.lower() -> new Pump.Off();
			case Pump.Tripped tripped when in.level() < in.lower() -> new Pump.Off();
			default -> pump;
		};
	}

	/**
	 * Manual command from Home Assistant or the UI. A tripped pump refuses to start.
	 *
	 * @param pump current pump state
	 * @param on whether the pump should run
	 * @param in current inputs
	 * @return Next pump state
	 */
	public static Pump command(final Pump pump, final boolean on, final PumpInputs in) {
		return switch (pump) {
			case Pump.Tripped tripped -> tripped;
			case Pump.Off off when on -> new Pump.On(in.now());
			case Pump.On running when !on -> new Pump.Off();
			default -> pump;
		};
	}
}
