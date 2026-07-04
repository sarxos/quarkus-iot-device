package pl.beczkochron.ws;

/**
 * Command from the web UI, for example {"entity":"pump","value":"ON"}.
 *
 * @param entity the entity id
 * @param value the value as in MQTT
 * @author Bartosz Firyn (sarxos)
 */
public record CommandMessage(String entity, String value) {}
