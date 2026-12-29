package com.github.sarxos.ha.examples.nightlight;

import static com.github.sarxos.ha.examples.nightlight.NightLightMeta.Entities.LIGHT;

import java.util.ArrayList;
import java.util.List;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;


/**
 * Remembers the changes of the light, so the test can check them. It is a second observer of the
 * same event. The night light does not know about it, and nothing had to change there.
 */
@Singleton
public class ChangeRecorder {

	private final List<Boolean> values = new ArrayList<>();

	void onLight(@Observes @Entity(LIGHT) final Changed<Boolean> change) {
		values.add(change.newValue());
	}

	/**
	 * Returns the values that the light had, and forgets them.
	 *
	 * @return New values of the light, the oldest first
	 */
	List<Boolean> drain() {
		final var drained = List.copyOf(values);
		values.clear();
		return drained;
	}
}
