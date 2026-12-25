package com.github.sarxos.ha.processor;

import java.util.List;


/**
 * Qualified names of the annotations and types the processor reads. The processor does not depend
 * on the API module, because the application loads the processor with all its dependencies into
 * javac. A test checks that these names match the real classes.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ApiNames {

	/**
	 * The device annotation {@code @HaDevice}.
	 */
	static final String HA_DEVICE = "com.github.sarxos.ha.api.HaDevice";

	/**
	 * The sensor annotation {@code @Sensor}.
	 */
	static final String SENSOR = "com.github.sarxos.ha.api.Sensor";

	/**
	 * The binary sensor annotation {@code @BinarySensor}.
	 */
	static final String BINARY_SENSOR = "com.github.sarxos.ha.api.BinarySensor";

	/**
	 * The switch annotation {@code @Switch}.
	 */
	static final String SWITCH = "com.github.sarxos.ha.api.Switch";

	/**
	 * The number annotation {@code @Numeric}.
	 */
	static final String NUMERIC = "com.github.sarxos.ha.api.Numeric";

	/**
	 * The reducer annotation {@code @Reducer}. A reducer method is not an entity for Home
	 * Assistant, but its state is a synthetic entity of the device, so it gets a constant too.
	 */
	static final String REDUCER = "com.github.sarxos.ha.api.Reducer";

	/**
	 * The CDI producer annotation. Producer methods carry entity annotations as qualifiers, so
	 * they are not entities.
	 */
	static final String PRODUCES = "jakarta.enterprise.inject.Produces";

	/**
	 * All entity annotations.
	 */
	static final List<String> ENTITY_ANNOTATIONS = List.of(SENSOR, BINARY_SENSOR, SWITCH, NUMERIC);

	/**
	 * All annotations of members that get a constant in the metamodel: the entity annotations
	 * and the reducer annotation.
	 */
	static final List<String> MEMBER_ANNOTATIONS = List.of(SENSOR, BINARY_SENSOR, SWITCH, NUMERIC, REDUCER);

	/**
	 * Not used, the class has constants only.
	 */
	private ApiNames() {
		// Names only, nothing to create.
	}
}
