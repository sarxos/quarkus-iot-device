package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.List;
import java.util.Map;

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

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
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

		final var fieldName = describe(field);
		final var values = Map.of(
			"fieldName", fieldName,
			"every", every);

		return new SamplingEntityException(substitute("""
			Field ${fieldName} has @Sampling(every = "${every}"), but its initial value is not \
			Source.of(...). Give the source of the values, for example \
			State<Boolean> leak = Source.of(Probe::isWet), or remove @Sampling.""", values));
	}

	/**
	 * Creates the exception for a field whose initial value is a source, but without
	 * {@code @Sampling}. The framework would not know how often to read the source.
	 *
	 * @param field the entity field
	 * @return New exception
	 */
	public static SamplingEntityException withoutSampling(final FieldInfo field) {

		final var fieldName = describe(field);
		final var values = Map.of("fieldName", fieldName);

		return new SamplingEntityException(substitute("""
			Field ${fieldName} has Source.of(...) as its initial value, but no @Sampling, so the \
			framework does not know how often to read the source. Add @Sampling(every = "1s") to \
			the field.""", values));
	}

	/**
	 * Creates the exception for a sampling entity without a valid {@code every}.
	 *
	 * @param field the sampling entity
	 * @param every the declared period
	 * @return New exception
	 */
	public static SamplingEntityException invalidPeriod(final FieldInfo field, final String every) {

		final var entity = describe(field);
		final var values = Map.of(
			"entity", entity,
			"every", every);

		return new SamplingEntityException(substitute("""
			Sampling entity ${entity} has @Sampling(every = "${every}"), which is not a positive \
			period. Use a period such as 1s, 60s or 5m.""", values));
	}

	/**
	 * Creates the exception for {@code @Sampling} or a source on an entity that takes commands.
	 *
	 * @param field the entity field
	 * @param annotation simple name of the entity annotation, for example {@code Switch}
	 * @return New exception
	 */
	public static SamplingEntityException writable(final FieldInfo field, final String annotation) {

		final var fieldName = describe(field);
		final var values = Map.of(
			"fieldName", fieldName,
			"annotation", annotation);

		return new SamplingEntityException(substitute("""
			Field ${fieldName} has @Sampling or Source.of(...), but it is a @${annotation}, which \
			takes commands from Home Assistant. The next sample would overwrite each command. \
			Sample only @Sensor and @BinarySensor.""", values));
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

		final var entity = describe(field);
		final var values = Map.of("entity", entity);

		return new SamplingEntityException(substitute("""
			Sampling entity ${entity} does not tell which bean gives the values. \
			Write a method reference in Source.of, for example Source.of(Probe::isWet), \
			or a lambda with a typed parameter, for example Source.of((Probe p) -> p.isWet()).\
			""", values));
	}

	/**
	 * Creates the exception for a sample whose source type has no bean.
	 *
	 * @param field the sampling entity
	 * @param source the type of the source bean
	 * @return New exception
	 */
	public static SamplingEntityException missingSource(final FieldInfo field, final DotName source) {

		final var entity = describe(field);
		final var sourceName = source.withoutPackagePrefix();
		final var values = Map.of(
			"entity", entity,
			"source", source,
			"sourceName", sourceName);

		return new SamplingEntityException(substitute("""
			Sampling entity ${entity} reads values from ${source}, but no bean has this type. \
			Add a bean that implements ${sourceName}, for example a simulator with @Singleton.\
			""", values));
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

		final var entity = describe(field);
		final var values = Map.of(
			"entity", entity,
			"source", source);

		return new SamplingEntityException(substitute("""
			Sampling entity ${entity} reads values from ${source}, but every bean of this type has \
			a qualifier. The framework looks up the source without a qualifier. \
			Remove the qualifier from one bean, or add @Default to it.""", values));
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

		final var entity = describe(field);
		final var beanNames = String.join(", ", beans);
		final var values = Map.of(
			"entity", entity,
			"source", source,
			"beanNames", beanNames);

		return new SamplingEntityException(substitute("""
			Sampling entity ${entity} reads values from ${source}, but more than one bean has this \
			type: ${beanNames}. Mark the simulator with @Reserve, or give the real bean \
			@Alternative and @Priority.""", values));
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

		final var entity = describe(field);
		final var values = Map.of(
			"entity", entity,
			"source", source,
			"bean", bean,
			"scope", scope);

		return new SamplingEntityException(substitute("""
			Sampling entity ${entity} reads values from ${source}, but its bean ${bean} is \
			@${scope}. The framework samples on ticks, outside any request or session. \
			Use @Singleton or @ApplicationScoped.""", values));
	}
}
