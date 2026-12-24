package com.github.sarxos.ha.deployment.errors;

import java.util.List;

import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;


/**
 * A sampling entity, a field with {@code @Sampling} whose initial value is {@code Source.of(...)},
 * is declared wrong, or a field has only one of the two.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class SamplingEntityException extends ModelException {

	private SamplingEntityException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for a field with {@code @Sampling} whose initial value is not a
	 * source.
	 *
	 * @param field the entity field
	 * @param every the declared period
	 * @return New exception
	 */
	public static SamplingEntityException withoutSample(final FieldInfo field, final String every) {
		return new SamplingEntityException("""
			Field %s has @Sampling(every = "%s"), but its initial value is not Source.of(...). \
			Give the source of the values, for example State<Boolean> leak = Source.of(Probe::isWet), \
			or remove @Sampling.""".formatted(describe(field), every));
	}

	/**
	 * Creates the exception for a field whose initial value is a source, but without
	 * {@code @Sampling}. The framework would not know how often to read the source.
	 *
	 * @param field the entity field
	 * @return New exception
	 */
	public static SamplingEntityException withoutSampling(final FieldInfo field) {
		return new SamplingEntityException("""
			Field %s has Source.of(...) as its initial value, but no @Sampling, so the framework \
			does not know how often to read the source. Add @Sampling(every = "1s") to the field.\
			""".formatted(describe(field)));
	}

	/**
	 * Creates the exception for a sampling entity without a valid {@code every}.
	 *
	 * @param field the sampling entity
	 * @param every the declared period
	 * @return New exception
	 */
	public static SamplingEntityException invalidPeriod(final FieldInfo field, final String every) {
		return new SamplingEntityException("""
			Sampling entity %s has @Sampling(every = "%s"), which is not a positive period. \
			Use a period such as 1s, 60s or 5m.""".formatted(describe(field), every));
	}

	/**
	 * Creates the exception for {@code @Sampling} or a source on an entity that takes commands.
	 *
	 * @param field the entity field
	 * @param annotation simple name of the entity annotation, for example {@code Switch}
	 * @return New exception
	 */
	public static SamplingEntityException writable(final FieldInfo field, final String annotation) {
		return new SamplingEntityException("""
			Field %s has @Sampling or Source.of(...), but it is a @%s, which takes commands from \
			Home Assistant. The next sample would overwrite each command. \
			Sample only @Sensor and @BinarySensor.\
			""".formatted(describe(field), annotation));
	}

	/**
	 * Creates the exception for a sample that does not give the type of its source. This happens
	 * when the lambda parameter has no type, because the compiler then takes {@code Object}, or
	 * when the argument of {@code Source.of} is not written in the declaration, for example a
	 * variable or a call that returns a function.
	 *
	 * @param field the sampling entity
	 * @return New exception
	 */
	public static SamplingEntityException untypedSampler(final FieldInfo field) {
		return new SamplingEntityException("""
			Sampling entity %s does not tell which bean gives the values. \
			Write a method reference in Source.of, for example Source.of(Probe::isWet), \
			or a lambda with a typed parameter, for example Source.of((Probe p) -> p.isWet()).\
			""".formatted(describe(field)));
	}

	/**
	 * Creates the exception for a sample whose source type has no bean.
	 *
	 * @param field the sampling entity
	 * @param source the type of the source bean
	 * @return New exception
	 */
	public static SamplingEntityException missingSource(final FieldInfo field, final DotName source) {
		return new SamplingEntityException("""
			Sampling entity %s reads values from %s, but no bean has this type. \
			Add a bean that implements %s, for example a simulator with @Singleton.\
			""".formatted(describe(field), source, source.withoutPackagePrefix()));
	}

	/**
	 * Creates the exception for a source type whose beans all have a qualifier. The framework
	 * looks up the source with the default qualifier, so it would not find any of them.
	 *
	 * @param field the sampling entity
	 * @param source the type of the source bean
	 * @return New exception
	 */
	public static SamplingEntityException qualifiedSource(final FieldInfo field, final DotName source) {
		return new SamplingEntityException("""
			Sampling entity %s reads values from %s, but every bean of this type has a qualifier. \
			The framework looks up the source without a qualifier. \
			Remove the qualifier from one bean, or add @Default to it.\
			""".formatted(describe(field), source));
	}

	/**
	 * Creates the exception for a source type with more than one bean, where CDI cannot choose.
	 *
	 * @param field the sampling entity
	 * @param source the type of the source bean
	 * @param beans the simple names of the bean classes
	 * @return New exception
	 */
	public static SamplingEntityException ambiguousSource(
		final FieldInfo field,
		final DotName source,
		final List<String> beans) {
		return new SamplingEntityException("""
			Sampling entity %s reads values from %s, but more than one bean has this type: %s. \
			Mark the simulator with @Reserve, or give the real bean @Alternative and @Priority.\
			""".formatted(describe(field), source, String.join(", ", beans)));
	}

	/**
	 * Creates the exception for a source bean whose scope does not last the whole run, for example
	 * a request. Ticks come outside such a scope, so each sample would fail.
	 *
	 * @param field the sampling entity
	 * @param source the type of the source bean
	 * @param bean the simple name of the bean class
	 * @param scope the simple name of the scope annotation
	 * @return New exception
	 */
	public static SamplingEntityException shortLivedSource(
		final FieldInfo field,
		final DotName source,
		final String bean,
		final String scope) {
		return new SamplingEntityException("""
			Sampling entity %s reads values from %s, but its bean %s is @%s. \
			The framework samples on ticks, outside any request or session. \
			Use @Singleton or @ApplicationScoped.\
			""".formatted(describe(field), source, bean, scope));
	}
}
