package com.github.sarxos.ha.runtime;

import java.time.Instant;


/**
 * Event - the restore window ended, so no more values from before the restart are restored, and
 * all devices are ready. Fired once, after the devices got {@link DeviceReadyEvent}.
 * <p>
 * Fired synchronously under the registry lock. Observers must not wait for IO.
 *
 * @param at time when the restore window ended
 * @author Bartosz Firyn (sarxos)
 */
public record RestoreEndedEvent(Instant at) {}
