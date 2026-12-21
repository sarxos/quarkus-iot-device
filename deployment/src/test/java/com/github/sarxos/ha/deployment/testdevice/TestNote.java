package com.github.sarxos.ha.deployment.testdevice;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;


/**
 * A device with a text of any length. For tests that need big messages.
 *
 * @author Bartosz Firyn (sarxos)
 */
@HaDevice(
	id = TestNote.ID,
	name = "Note")
public class TestNote {

	/**
	 * Device identifier.
	 */
	public static final String ID = "note";

	/**
	 * The text. Has no value at the start.
	 */
	@Sensor(name = "Text")
	State<String> text;

	/**
	 * Sets a new text.
	 *
	 * @param text the text
	 */
	public void write(final String text) {
		this.text.set(text);
	}
}
