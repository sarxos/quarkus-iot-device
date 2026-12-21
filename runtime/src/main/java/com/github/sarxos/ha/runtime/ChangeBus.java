package com.github.sarxos.ha.runtime;

import java.util.Map;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;

import jakarta.enterprise.event.Event;
import jakarta.enterprise.util.TypeLiteral;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Tells the application and the transports about changes of entities. It fires {@link Changed}
 * events with the entity qualifier and the exact value type, so observers can declare
 * {@code @Observes @Entity("pump") Changed<Boolean>} as well as {@code @Observes Changed<?>}.
 * Synchronous observers (domain rules) run first, asynchronous ones (transports) afterwards.
 * <p>
 * A failure of a synchronous observer goes back to the caller. A failure of an asynchronous
 * observer cannot go back, because the caller is gone. ArC logs it as an error, with the observer
 * method, so the stage that {@code fireAsync} returns is not used here.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class ChangeBus {

	private static final Map<Class<?>, TypeLiteral<? extends Changed<?>>> TYPES = Map.of(
		Double.class, new TypeLiteral<Changed<Double>>() {},
		Integer.class, new TypeLiteral<Changed<Integer>>() {},
		Long.class, new TypeLiteral<Changed<Long>>() {},
		Boolean.class, new TypeLiteral<Changed<Boolean>>() {},
		String.class, new TypeLiteral<Changed<String>>() {});

	@Inject
	Event<Changed<?>> events;

	@Inject
	Event<OverrideChangedEvent> overrides;

	/**
	 * Fires the change to synchronous observers and then to asynchronous ones.
	 *
	 * @param change the change to fire
	 * @param valueType type of the entity value, selects the event type
	 */
	@SuppressWarnings("unchecked")
	void fire(final Changed<?> change, final Class<?> valueType) {

		final var type = TYPES.get(valueType);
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
}
