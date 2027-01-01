package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.SensorSampler.SAMPLING_REGISTRATION_PRIORITY;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.runtime.SamplingEntities.SamplingEntity;

import io.quarkus.arc.Arc;
import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.spi.DefinitionException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Samples the sampling entities - entity fields whose initial value is a {@link Source}.
 * <p>
 * At start it takes the source out of each field, puts a real entity state into the field and
 * registers the state. From then on the field holds the last sampled value, like any other entity
 * field. When the device starts, on the first tick, and then every period of the field, it applies
 * the sampler to the source bean and sets the result on the state.
 * <p>
 * The build does not inject these fields, so the device constructor leaves the source in them.
 */
@Singleton
public class EntitySampler {

	/**
	 * Startup priority of the registration of the sampling entities, just before the sampling sensor
	 * methods. A device reads its sensors in the order of their registration, and a sensor method can
	 * use a sampling entity, so the entity must have its value first.
	 */
	static final int ENTITY_REGISTRATION_PRIORITY = SAMPLING_REGISTRATION_PRIORITY - 1;

	/**
	 * Value of every sampling entity before the first successful read. Only the source knows the
	 * value, so OFF for a binary sensor would be made up. The transports do not publish an entity
	 * without a value, and Home Assistant displays it as unknown.
	 */
	private static final Object NOT_READ_YET = null;

	@Inject
	SamplingEntities entities;

	@Inject
	DeviceModel model;

	@Inject
	DeviceRegistry registry;

	@Inject
	ChangeBus bus;

	@Inject
	TimeService time;

	/**
	 * Sampling entities with their states, set once at start.
	 */
	private volatile List<BoundEntity> bound = List.of();

	/**
	 * Replaces the sources in the device fields with entity states. It runs before the sensor
	 * methods are registered, because they can read these fields, and before the devices start,
	 * because the start needs every entity.
	 *
	 * @param event the startup event, used only to run at start
	 */
	void bind(@Observes @Priority(ENTITY_REGISTRATION_PRIORITY) final StartupEvent event) {
		bound = entities
			.entities()
			.stream()
			.map(this::bind)
			.toList();
	}

	/**
	 * Samples the entities that are due on this tick. A device that is not ready yet reads its
	 * sensors itself, see {@link Initializing}.
	 *
	 * @param tick the tick
	 */
	void sample(@Observes @Priority(TickPriority.SAMPLING_ENTITIES) final Tick tick) {
		bound
			.stream()
			.filter(entity -> registry.isRunning(entity.state()))
			.filter(entity -> isDue(entity, tick))
			.forEach(EntitySampler::sampleOrWarn);
	}

	@SuppressWarnings("unchecked")
	private BoundEntity bind(final SamplingEntity entity) {

		final var address = entity.address();
		final var descriptor = model.entity(address);
		final var device = bean(entity.deviceClass());
		final var source = bean(entity.sourceClass());
		final var member = member(entity);
		final var sample = (Source<Object, Object>) read(member, device, entity);
		final var state = new EntityState<Object>(descriptor, NOT_READ_YET, registry, bus, time);
		final var every = descriptor.every();
		final var boundEntity = new BoundEntity(state, sample, source, every);

		state.resampleWith(() -> sample(boundEntity));
		write(member, device, state);
		registry.register(state);

		return boundEntity;
	}

	private static Object bean(final String className) {

		final var type = load(className);
		final var instance = Arc
			.container()
			.instance(type);

		// The build checks that a bean of the source type exists. A missing bean here means that
		// a build profile or a property removed it after the build.

		if (!instance.isAvailable()) {
			throw new DefinitionException("No bean of type " + className + " is available");
		}

		return instance.get();
	}

	private static Class<?> load(final String className) {

		final var loader = Thread
			.currentThread()
			.getContextClassLoader();

		try {
			return Class.forName(className, false, loader);
		} catch (final ClassNotFoundException e) {
			throw new IllegalStateException("Class " + className + " of a sampling entity is missing", e);
		}
	}

	private static Field member(final SamplingEntity entity) {

		final var owner = load(entity.declaringClass());

		try {
			final var member = owner.getDeclaredField(entity.fieldName());
			member.setAccessible(true);
			return member;
		} catch (final NoSuchFieldException e) {
			throw new IllegalStateException("Field " + entity.fieldName() + " of " + owner + " is missing", e);
		}
	}

	private static Object read(final Field member, final Object device, final SamplingEntity entity) {

		final Object value;

		try {
			value = member.get(device);
		} catch (final IllegalAccessException e) {
			throw new IllegalStateException("Cannot read field " + member, e);
		}

		// The build found Source.of in the constructor, but code that runs after the constructor,
		// for example @PostConstruct, can put another value into the field.

		if (value instanceof Source<?, ?>) {
			return value;
		}

		throw new DefinitionException("""
			Field %s must hold the Source given in its declaration, but it holds %s. \
			Do not assign the field outside its declaration.""".formatted(member, value));
	}

	private static void write(final Field member, final Object device, final Object state) {
		try {
			member.set(device, state);
		} catch (final IllegalAccessException e) {
			throw new IllegalStateException("Cannot write field " + member, e);
		}
	}

	private static boolean isDue(final BoundEntity entity, final Tick tick) {

		final var first = tick.sequence() == 1;

		if (first) {
			return true;
		}

		return tick.every(entity.every());
	}

	/**
	 * Samples one entity. A failed read gives a warning.
	 *
	 * @param entity the entity
	 */
	private static void sampleOrWarn(final BoundEntity entity) {

		final var state = entity.state();

		sample(entity).ifPresent(error -> Log
			.warnf(error, "Sampling of %s failed, the value stays %s", state.address(), state.get()));
	}

	/**
	 * Applies the sampler of one entity to its source and sets the result. A failing source, for
	 * example a disconnected probe, must not stop the other entities. The entity keeps its last
	 * value.
	 *
	 * @param entity the entity
	 * @return The error of the read, empty when it gave a result
	 */
	private static Optional<Throwable> sample(final BoundEntity entity) {

		final var state = entity.state();
		final Object value;

		try {
			value = entity
				.sample()
				.read(entity.source());
		} catch (final Exception | LinkageError e) {
			return Optional.of(e);
		}

		state.set(value);

		return Optional.empty();
	}

	/**
	 * A sampling entity after start.
	 *
	 * @param state the entity state, which the field now holds
	 * @param sample the source taken out of the field
	 * @param source the bean that gives the values
	 * @param every the period between samples
	 */
	private record BoundEntity(
		EntityState<Object> state,
		Source<Object, Object> sample,
		Object source,
		Duration every) {}
}
