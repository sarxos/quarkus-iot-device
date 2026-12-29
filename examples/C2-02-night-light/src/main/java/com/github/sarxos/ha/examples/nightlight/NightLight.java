package com.github.sarxos.ha.examples.nightlight;

import static com.github.sarxos.ha.examples.nightlight.NightLightMeta.Entities.LIGHT;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;

import io.quarkus.logging.Log;
import jakarta.enterprise.event.Observes;


/**
 * A night light with a switch. It is the first device that does something when its value changes.
 * There is no real lamp yet, so it writes to the log.
 */
@HaDevice(
	name = "Night Light",
	manufacturer = "sarxos",
	model = "NL-1")
public class NightLight {

	/**
	 * The light. ON means that it shines.
	 */
	@Switch(
		name = "Light",
		icon = "mdi:lightbulb-night")
	State<Boolean> light;

	/**
	 * Reacts to each change of the light. It does not matter who changed it - Home Assistant, the
	 * panel in the browser, or the value that came back after a restart. The {@link Entity}
	 * qualifier chooses one entity. Without it the method would get the changes of all entities.
	 *
	 * @param change the change, with the old value, the new value and who made it
	 */
	void onLight(@Observes @Entity(LIGHT) final Changed<Boolean> change) {

		final var isLit = change.newValue();
		final var source = change.source();

		if (isLit) {
			Log.infof("Good night! The light is ON, changed by %s", source);
		} else {
			Log.infof("Good morning! The light is OFF, changed by %s", source);
		}
	}
}
