package com.github.sarxos.ha.runtime;

import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toUnmodifiableMap;

import java.util.Map;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.util.TypeLiteral;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Tells the application and the transports about changes of entities. It fires {@link Changed}
 * events with the entity qualifier and the exact value type, so observers can declare
 * {@code @Observes @Entity("pump") Changed<Boolean>}, {@code @Observes Changed<Heater>} for a
 * reducer state, or {@code @Observes Changed<?>}. Synchronous observers (domain rules) run first,
 * asynchronous ones (transports) afterwards.
 * <p>
 * The bus fires through {@link Event}, so the observers get all that CDI gives: the order of
 * {@code @Priority}, the transaction phases, and the request context of asynchronous observers.
 * The event type comes from a literal that the extension generated for the value type at build
 * time, see {@link ChangeTypes}.
 * <p>
 * A failure of a synchronous observer goes back to the caller. A failure of an asynchronous
 * observer cannot go back, because the caller is gone. ArC logs it as an error, with the observer
 * method, so the stage that {@code fireAsync} returns is not used here.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class ChangeBus {

	/**
	 * Event types by the value type of the entities. Set once, when the bean is created, and only
	 * read after that.
	 */
	private Map<Class<?>, TypeLiteral<? extends Changed<?>>> types = Map.of();

	@Inject
	Event<Changed<?>> events;

	@Inject
	Event<OverrideChangedEvent> overrides;

	@Inject
	DeviceModel model;

	/**
	 * Creates the event type of each value type of the entities. The extension generates the
	 * literals as application classes, so they come from the context class loader of the
	 * application. The class loader of a device is not enough: in dev mode a device from a
	 * library jar has the base class loader, which does not see the application classes.
	 */
	@PostConstruct
	void createTypes() {

		final var loader = Thread
			.currentThread()
			.getContextClassLoader();

		types = model
			.entities()
			.stream()
			.map(EntityDescriptor::valueType)
			.distinct()
			.collect(toUnmodifiableMap(identity(), type -> ChangeTypes.literalOf(type, loader)));
	}

	/**
	 * Fires the change to synchronous observers and then to asynchronous ones.
	 *
	 * @param change the change to fire
	 * @param valueType type of the entity value, selects the event type
	 * @throws IllegalStateException when no entity of the model has this value type
	 */
	@SuppressWarnings("unchecked")
	void fire(final Changed<?> change, final Class<?> valueType) {

		final var type = typeOf(valueType);
		final var qualifier = Entity.Literal.of(change.entity());
		final var event = (Event<Changed<?>>) (Event<?>) events.select(type, qualifier);

		event.fire(change);
		event.fireAsync(change);
	}

	/**
	 * Fires the start or the end of an override that did not change the value.
	 *
	 * @param change the change of the override
	 */
	void fire(final OverrideChangedEvent change) {
		overrides.fireAsync(change);
	}

	/**
	 * Returns the event type of a value type.
	 *
	 * @param valueType the value type of an entity
	 * @return The literal of {@code Changed<V>}
	 * @throws IllegalStateException when no entity of the model has this value type
	 */
	private TypeLiteral<? extends Changed<?>> typeOf(final Class<?> valueType) {

		final var type = types.get(valueType);

		if (type == null) {
			throw new IllegalStateException("""
				No entity of the device model has values of type %s, so the extension made no \
				event type for it.""".formatted(valueType.getName()));
		}

		return type;
	}
}
