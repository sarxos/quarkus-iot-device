package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.runtime.DeviceMessage.Directive;
import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;

import io.quarkus.logging.Log;


/**
 * The normal behavior of a device - orders take effect at once. Directives come too late, for
 * example a restored value after the restore, and are ignored.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class Running implements DeviceBehavior {

	/**
	 * The only instance. The behavior has no state.
	 */
	static final Running INSTANCE = new Running();

	/**
	 * Use {@link #INSTANCE}.
	 */
	private Running() {
	}

	@Override
	public Transition receive(final DeviceMessage message, final DeviceContext context) {
		return switch (message) {
			case SetValue order -> Transition.stay(this, context.execute(order));
			case Directive directive -> ignore(directive);
		};
	}

	private Transition ignore(final Directive directive) {

		// TRACE, because during the restore window each retained state of a running device comes
		// here, and DEBUG would hide the queued commands.

		Log.tracef("Directive %s is ignored, because the device is already running", directive);

		return Transition.stay(this, CommandResult.rejected("The device is already running"));
	}

	@Override
	public boolean isHolding(final EntityState<?> state) {
		return false;
	}
}
