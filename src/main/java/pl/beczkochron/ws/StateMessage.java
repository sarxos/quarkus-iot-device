package pl.beczkochron.ws;

/**
 * State of one entity sent to the web UI.
 *
 * @param entity the entity id
 * @param value the state as in MQTT
 * @author Bartosz Firyn (sarxos)
 */
public record StateMessage(String entity, String value) {}
