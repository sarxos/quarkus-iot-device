package com.github.sarxos.ha.api;

import java.time.Duration;
import java.util.function.Function;


/**
 * Source of the values of a sampling entity. The device gives it as the initial value of a
 * read-only entity field with {@code every}:
 *
 * <pre>
 * &#64;BinarySensor(
 * 	name = "Leak",
 * 	deviceClass = MOISTURE,
 * 	every = "1s")
 * State&lt;Boolean&gt; leak = Sample.of(MoistureProbe::isWet);
 * </pre>
 *
 * At start the framework replaces the sample with the real entity state. The field then holds the
 * last sampled value, so rules, observers and tests read the same value as Home Assistant. Every
 * period the framework takes the bean of type {@code B} from CDI and applies the sampler to it. CDI
 * selects the bean, so a simulator and real hardware can be exchanged with alternatives or build
 * profiles.
 * <p>
 * The sampler takes the bean as its argument. A method reference without an object, for example
 * {@code MoistureProbe::isWet}, or a lambda with a typed parameter, for example
 * {@code (LevelSensor s) -> HEIGHT - s.distance()}, compiles. A lambda without a parameter, a
 * static method reference and a method reference with an object do not compile. Such samplers read
 * hardware that CDI cannot exchange, or read a field before injection.
 * <p>
 * The build reads the type {@code B} from the bytecode of the device constructor. It fails when no
 * bean has this type, or when {@code T} is not the value type of the entity.
 *
 * @author Bartosz Firyn (sarxos)
 * @param <B> type of the bean that gives the values, for example a hardware probe
 * @param <T> value type of the entity
 */
public final class Sample<B, T> implements State<T> {

	/**
	 * Function that reads one value from the bean.
	 */
	private final Function<B, T> sampler;

	/**
	 * Creates the sample. Use {@link #of(Function)}.
	 *
	 * @param sampler function that reads one value from the bean
	 */
	private Sample(final Function<B, T> sampler) {
		this.sampler = sampler;
	}

	/**
	 * Creates the source of the values of a sampling entity.
	 *
	 * @param <B> type of the CDI bean that gives the values (it HAS TO be a CDI bean)
	 * @param <T> value type of the entity
	 * @param sampler function that reads one value from the bean
	 * @return Placeholder state, replaced by the framework at start
	 */
	public static <B, T> State<T> of(final Function<B, T> sampler) {
		return new Sample<>(sampler);
	}

	/**
	 * Reads one value from the bean. The framework calls it every period.
	 *
	 * @param source the bean that gives the values
	 * @return Sampled value
	 */
	public T sample(final B source) {
		return sampler.apply(source);
	}

	/**
	 * Not supported. The framework replaces the sample with the entity state at start.
	 *
	 * @return Never returns
	 * @throws IllegalStateException always
	 */
	@Override
	public String id() {
		throw notReplaced();
	}

	/**
	 * Not supported. The framework replaces the sample with the entity state at start.
	 *
	 * @return Never returns
	 * @throws IllegalStateException always
	 */
	@Override
	public T get() {
		throw notReplaced();
	}

	/**
	 * Not supported. The framework replaces the sample with the entity state at start.
	 *
	 * @param value not used
	 * @throws IllegalStateException always
	 */
	@Override
	public void set(final T value) {
		throw notReplaced();
	}

	/**
	 * Not supported. The framework replaces the sample with the entity state at start.
	 *
	 * @return Never returns
	 * @throws IllegalStateException always
	 */
	@Override
	public Duration age() {
		throw notReplaced();
	}

	private static IllegalStateException notReplaced() {
		return new IllegalStateException("""
			The sample is not replaced by the entity state yet. The framework replaces it at start, \
			so read the entity in an observer or a rule, not in a constructor or @PostConstruct.""");
	}
}
