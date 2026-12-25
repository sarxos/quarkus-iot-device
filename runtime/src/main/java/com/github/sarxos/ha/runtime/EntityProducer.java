package com.github.sarxos.ha.runtime;

import java.util.Optional;

import org.apache.commons.lang3.Range;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.runtime.HaConfig.EntityConfig;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.spi.DefinitionException;
import jakarta.enterprise.inject.spi.InjectionPoint;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Creates entities at their injection points. The extension describes every entity at build time
 * and checks it there. The producer only finds the descriptor of the injected field in
 * {@link DeviceModel}, picks the initial value and creates the state.
 * <p>
 * There is one producer method per entity annotation, because each annotation is a separate
 * qualifier. All of them do the same work.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class EntityProducer {

	/**
	 * Initial value of binary sensors and switches.
	 */
	private static final Boolean OFF = Boolean.FALSE;

	@Inject
	DeviceRegistry registry;

	@Inject
	ChangeBus bus;

	@Inject
	TimeService time;

	@Inject
	HaConfig config;

	@Inject
	DeviceModel model;

	/**
	 * Creates a {@link Sensor} entity, initially without value.
	 *
	 * @param <T> type of the entity value
	 * @param ip the injection point
	 * @return New entity state
	 */
	@Produces
	@Dependent
	@Sensor(name = "")
	<T> State<T> sensor(final InjectionPoint ip) {
		return create(ip);
	}

	/**
	 * Creates a {@link BinarySensor} entity, initially OFF.
	 *
	 * @param <T> type of the entity value
	 * @param ip the injection point
	 * @return New entity state
	 */
	@Produces
	@Dependent
	@BinarySensor(name = "")
	<T> State<T> binarySensor(final InjectionPoint ip) {
		return create(ip);
	}

	/**
	 * Creates a {@link Switch} entity, initially OFF.
	 *
	 * @param <T> type of the entity value
	 * @param ip the injection point
	 * @return New entity state
	 */
	@Produces
	@Dependent
	@Switch(name = "")
	<T> State<T> switchEntity(final InjectionPoint ip) {
		return create(ip);
	}

	/**
	 * Creates a {@link Numeric} entity. The initial value comes from configuration or from the
	 * annotation.
	 *
	 * @param <T> type of the entity value
	 * @param ip the injection point
	 * @return New entity state
	 * @throws DefinitionException when the initial value is outside the range
	 */
	@Produces
	@Dependent
	@Numeric(name = "")
	<T> State<T> numeric(final InjectionPoint ip) {
		return create(ip);
	}

	@SuppressWarnings("unchecked")
	private <T> State<T> create(final InjectionPoint ip) {

		final var descriptor = describe(ip);
		final var initial = (T) initialValue(descriptor);
		final var state = new EntityState<T>(descriptor, initial, registry, bus, time);

		registry.register(state);

		return state;
	}

	private EntityDescriptor describe(final InjectionPoint ip) {

		final var bean = ip.getBean();
		final var member = ip.getMember();

		// The bean is missing when the entity is looked up programmatically, for example with
		// CDI.current(). Such a lookup has no device, so it cannot give an entity.

		if (bean == null) {
			throw new DefinitionException("""
				Entity %s must be a field of a device class annotated with @HaDevice.\
				""".formatted(member));
		}

		final var beanClass = bean.getBeanClass();
		final var fieldName = member.getName();
		final var entityId = Names.snake(fieldName);

		return model.entity(beanClass, entityId);
	}

	private Object initialValue(final EntityDescriptor descriptor) {
		return switch (descriptor.kind()) {
			case SENSOR, REDUCER -> null;
			case BINARY_SENSOR, SWITCH -> OFF;
			case NUMERIC -> numericInitialValue(descriptor);
		};
	}

	/**
	 * Returns the initial value of a number. A value in the configuration wins over the value in
	 * the annotation.
	 */
	private Object numericInitialValue(final EntityDescriptor descriptor) {

		final var id = descriptor.id();
		final var entities = config.entities();
		final var initial = Optional
			.ofNullable(entities.get(id))
			.flatMap(EntityConfig::initial)
			.orElse(descriptor.initial());

		final var valueType = descriptor.valueType();

		checkRange(descriptor, initial);

		return Values.fromDouble(initial, valueType);
	}

	/**
	 * Checks the initial value of a number. The build checks only a value declared in the
	 * annotation. A value from the configuration, or the default value, is known only at runtime,
	 * so the check happens here.
	 */
	private static void checkRange(final EntityDescriptor descriptor, final double initial) {

		final var range = Range.of(descriptor.min(), descriptor.max());
		final var inside = range.contains(initial);

		if (inside) {
			return;
		}

		final var id = descriptor.id();

		throw new DefinitionException("""
			Initial value %s of number %s is outside its range %s. \
			Set ha.entities.%s.initial, or initial in the annotation, to a value in the range.\
			""".formatted(initial, id, range, id));
	}
}
