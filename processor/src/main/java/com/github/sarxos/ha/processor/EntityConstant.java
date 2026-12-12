package com.github.sarxos.ha.processor;

/**
 * One constant of the metamodel - the identifier of one device entity.
 *
 * @param name the name of the constant, for example {@code LIQUID_LEVEL}
 * @param id the entity identifier, for example {@code liquid_level}
 * @param kind the kind of the entity for the javadoc, for example {@code Sensor}
 * @param member the javadoc reference to the declaring member, for example {@code Tank#level}
 * @author Bartosz Firyn (sarxos)
 */
record EntityConstant(String name, String id, String kind, String member) {
}
