package com.github.sarxos.ha.projection;

import static java.lang.Character.isISOControl;
import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.StringUtils.leftPad;

import java.util.List;

import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.EntityDescriptor;


/**
 * Makes the YAML of a Home Assistant dashboard card for one device. The user pastes it into a
 * dashboard in the card editor of Home Assistant.
 * <p>
 * The card is a vertical stack. On top is an entities card with every entity of the device. Below
 * is a history graph of the sensors with the measurement state class, when the device has such
 * sensors. Entities are named by {@link EntityDescriptor#homeAssistantId()}, the identifier that
 * discovery gives to Home Assistant.
 * <p>
 * The structure of the card is small and fixed, so the YAML is written directly, without a YAML
 * library. Free text, the device name, is written as a quoted string.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class LovelaceCard {

	/**
	 * State class of sensors that go into the history graph.
	 */
	private static final String MEASUREMENT = "measurement";

	/**
	 * How many hours of history the graph shows.
	 */
	private static final int HOURS_TO_SHOW = 24;

	/**
	 * Number of hex digits in a YAML escape such as {@code \}{@code u000d}.
	 */
	private static final int UNICODE_DIGITS = 4;

	/**
	 * Hidden, because the class has static methods only.
	 */
	private LovelaceCard() {
		// Writes cards, but never becomes one.
	}

	/**
	 * Makes the YAML of the card.
	 *
	 * @param device the device
	 * @param entities the entities of the device, in the order the card shows them
	 * @return YAML of the card, ending with a new line
	 */
	public static String yaml(final DeviceDescriptor device, final List<EntityDescriptor> entities) {

		final var name = device.name();
		final var title = quoted(name);
		final var yaml = new StringBuilder()
			.append("type: vertical-stack\n")
			.append("cards:\n")
			.append("  - type: entities\n")
			.append("    title: ")
			.append(title)
			.append('\n');

		entities(yaml, entities);

		final var measurements = entities
			.stream()
			.filter(LovelaceCard::isMeasurement)
			.toList();

		final var hasMeasurements = !measurements.isEmpty();

		if (hasMeasurements) {
			yaml
				.append("  - type: history-graph\n")
				.append("    hours_to_show: ")
				.append(HOURS_TO_SHOW)
				.append('\n');
			entities(yaml, measurements);
		}

		return yaml.toString();
	}

	/**
	 * Writes the list of entities of one card.
	 *
	 * @param yaml the YAML written so far
	 * @param entities the entities to list
	 */
	private static void entities(final StringBuilder yaml, final List<EntityDescriptor> entities) {

		// Without items the key would hold null, and Home Assistant wants a list.

		if (entities.isEmpty()) {
			yaml.append("    entities: []\n");
			return;
		}

		yaml.append("    entities:\n");

		// Entity identifiers hold only lower case letters, digits, underscores and one dot, so they
		// need no quotes.

		for (final var entity : entities) {
			yaml
				.append("      - entity: ")
				.append(entity.homeAssistantId())
				.append('\n');
		}
	}

	/**
	 * Tells whether the history graph shows the entity.
	 *
	 * @param entity the entity
	 * @return True for sensors with the measurement state class
	 */
	private static boolean isMeasurement(final EntityDescriptor entity) {
		return MEASUREMENT.equals(entity.stateClass());
	}

	/**
	 * Writes text as a YAML string in double quotes. Inside such a string, a backslash and a double
	 * quote are escaped with a backslash, the same as in JSON. YAML does not allow control
	 * characters there, so they are escaped too.
	 *
	 * @param text the text
	 * @return Quoted text
	 */
	private static String quoted(final String text) {

		final var escaped = text
			.chars()
			.mapToObj(LovelaceCard::escaped)
			.collect(joining());

		return "\"" + escaped + "\"";
	}

	/**
	 * Escapes one character of a YAML string in double quotes. A new line becomes {@code \n},
	 * another control character becomes {@code \}{@code uXXXX}, for example {@code \}{@code u000d}
	 * for a carriage return.
	 *
	 * @param character the character
	 * @return The character, escaped when needed
	 */
	private static String escaped(final int character) {
		return switch (character) {
			case '\\' -> "\\\\";
			case '"' -> "\\\"";
			case '\n' -> "\\n";
			default -> toUnicodeString(character);
		};
	}

	/**
	 * Writes a character that has no short escape. A control character becomes a YAML escape
	 * with four hex digits, any other character stays as it is.
	 *
	 * @param character the character
	 * @return The character, or its escape for a control character
	 */
	private static String toUnicodeString(final int character) {

		final var control = isISOControl(character);

		if (control) {
			return unicode(character);
		} else {
			return String.valueOf((char) character);
		}
	}

	/**
	 * Writes a character as a YAML escape with four hex digits.
	 *
	 * @param character the character
	 * @return Escape, for example {@code \}{@code u0007}
	 */
	private static String unicode(final int character) {

		final var hex = Integer.toHexString(character);
		final var digits = leftPad(hex, UNICODE_DIGITS, '0');

		return "\\u" + digits;
	}
}
