package com.github.sarxos.ha.runtime;

import static org.apache.commons.lang3.StringUtils.isBlank;

import java.lang.annotation.Annotation;
import java.lang.reflect.ParameterizedType;
import java.util.Optional;

import org.apache.commons.lang3.Range;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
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
 * Creates entities at their injection points. The annotation on the field describes the entity, the
 * field name gives its identifier and the declaring class, annotated with {@link HaDevice}, gives
 * the device.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class EntityProducer {

	@Inject
	DeviceRegistry registry;

	@Inject
	ChangeBus bus;

	@Inject
	TimeService time;

	@Inject
	HaConfig config;

	/**
	 * Creates a {@link Sensor} entity.
	 *
	 * @param <T> type of the entity value
	 * @param ip the injection point
	 * @return New entity state
	 */
	@Produces
	@Dependent
	@Sensor(name = "")
	<T> State<T> sensor(final InjectionPoint ip) {

		final var sensor = qualifier(ip, Sensor.class);
		final var descriptor = describe(ip)
			.kind(EntityKind.SENSOR)
			.name(sensor.name())
			.unit(sensor.unit())
			.deviceClass(sensor.deviceClass())
			.stateClass(sensor.stateClass());

		return create(descriptor, null);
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

		final var sensor = qualifier(ip, BinarySensor.class);
		final var descriptor = describe(ip)
			.kind(EntityKind.BINARY_SENSOR)
			.name(sensor.name())
			.deviceClass(sensor.deviceClass());

		return create(descriptor, false);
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

		final var toggle = qualifier(ip, Switch.class);
		final var descriptor = describe(ip)
			.kind(EntityKind.SWITCH)
			.name(toggle.name());

		return create(descriptor, false);
	}

	/**
	 * Creates a {@link Numeric} entity. The initial value comes from configuration or from the
	 * annotation and must be within the declared range.
	 *
	 * @param <T> type of the entity value
	 * @param ip the injection point
	 * @return New entity state
	 * @throws DefinitionException when the range is empty or the initial value is outside it
	 */
	@Produces
	@Dependent
	@Numeric(name = "")
	<T> State<T> numeric(final InjectionPoint ip) {

		final var numeric = qualifier(ip, Numeric.class);
		final var id = entityId(ip);
		final var initial = initialValue(id, numeric);

		checkRange(id, numeric, initial);

		final var descriptor = describe(ip)
			.kind(EntityKind.NUMERIC)
			.name(numeric.name())
			.unit(numeric.unit())
			.range(numeric.min(), numeric.max())
			.step(numeric.step())
			.mode(numeric.mode());

		return create(descriptor, initial);
	}

	private EntityDescriptor.Builder describe(final InjectionPoint ip) {

		final var id = entityId(ip);

		return EntityDescriptor.builder()
			.device(device(ip))
			.id(id)
			.valueType(valueType(ip, id));
	}

	@SuppressWarnings("unchecked")
	private <T> State<T> create(final EntityDescriptor.Builder builder, final Object initial) {

		final var descriptor = builder.build();
		final var value = initialValue(initial, descriptor.valueType());
		final var state = new EntityState<T>(descriptor, (T) value, registry, bus, time);

		registry.register(state);

		return state;
	}

	private double initialValue(final String id, final Numeric numeric) {

		final var configured = Optional.ofNullable(config.entities().get(id));

		return configured
			.flatMap(EntityConfig::initial)
			.orElse(numeric.initial());
	}

	private static Object initialValue(final Object initial, final Class<?> valueType) {

		if (initial instanceof Double number && valueType != Boolean.class) {
			return Values.fromDouble(number, valueType);
		}

		return initial;
	}

	private static void checkRange(final String id, final Numeric numeric, final double initial) {

		if (numeric.min() > numeric.max()) {
			throw new DefinitionException("Entity " + id + " has min " + numeric.min()
				+ " greater than max " + numeric.max());
		}

		final var range = Range.of(numeric.min(), numeric.max());

		if (!range.contains(initial)) {
			throw new DefinitionException("Initial value " + initial + " of entity " + id
				+ " is outside range " + range);
		}
	}

	private DeviceDescriptor device(final InjectionPoint ip) {

		if (ip.getBean() == null) {
			throw new DefinitionException("Entity " + ip.getMember()
				+ " must be injected into a bean annotated with @HaDevice");
		}

		final var beanClass = ip
			.getBean()
			.getBeanClass();
		final var device = beanClass.getAnnotation(HaDevice.class);

		if (device == null) {
			throw new DefinitionException("Entity " + ip.getMember().getName() + " is declared in "
				+ beanClass.getName() + " which is not annotated with @HaDevice");
		}

		return registry.device(beanClass, () -> describeDevice(beanClass, device));
	}

	private static DeviceDescriptor describeDevice(final Class<?> beanClass, final HaDevice device) {

		final var id = isBlank(device.id())
			? Names.snake(beanClass.getSimpleName())
			: device.id();
		final var name = device.name();
		final var manufacturer = device.manufacturer();
		final var model = device.model();

		return new DeviceDescriptor(id, name, manufacturer, model, beanClass);
	}

	private static String entityId(final InjectionPoint ip) {

		final var fieldName = ip
			.getMember()
			.getName();

		return Names.snake(fieldName);
	}

	private static Class<?> valueType(final InjectionPoint ip, final String id) {

		final var type = ip.getType();

		if (type instanceof ParameterizedType parameterized
			&& parameterized.getActualTypeArguments()[0] instanceof Class<?> valueType) {
			return valueType;
		}

		throw new DefinitionException("Entity " + id + " must be declared as State<Double>, State<Integer>, "
			+ "State<Long>, State<Boolean> or State<String> but is " + type);
	}

	private static <A extends Annotation> A qualifier(final InjectionPoint ip, final Class<A> type) {
		return ip
			.getQualifiers()
			.stream()
			.filter(type::isInstance)
			.map(type::cast)
			.findFirst()
			.orElseThrow();
	}
}
