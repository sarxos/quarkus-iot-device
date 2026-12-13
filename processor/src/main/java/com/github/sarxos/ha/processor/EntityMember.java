package com.github.sarxos.ha.processor;

import javax.lang.model.element.Element;


/**
 * A field or a method that declares an entity of a device.
 *
 * @param element the field or method
 * @param annotation the qualified name of the entity annotation, like {@link ApiNames#SENSOR}
 * @param id the entity identifier, for example {@code liquid_level}
 * @author Bartosz Firyn (sarxos)
 */
record EntityMember(Element element, String annotation, String id) {
}
