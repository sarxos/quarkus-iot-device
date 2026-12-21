package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;


/**
 * Event - an override started or ended, but the value stayed the same, for example when the source
 * of a sensor has the same value as the override at its end. There is no {@link Changed} then, and
 * a transport that shows whether a value is overridden would not know about it. When the value also
 * changes, only {@link Changed} is fired.
 * <p>
 * Fired asynchronously, like {@link Changed} for transports.
 *
 * @param address address of the entity
 * @param source who started or ended the override
 * @author Bartosz Firyn (sarxos)
 */
public record OverrideChangedEvent(
	EntityAddress address,
	String source) {}
