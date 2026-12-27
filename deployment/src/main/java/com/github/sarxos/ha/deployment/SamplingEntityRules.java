package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.OBJECT;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isReadOnlyEntity;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;

import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.errors.SamplingEntityException;

import io.quarkus.arc.processor.BeanDeploymentValidator.ValidationContext;
import io.quarkus.arc.processor.BeanInfo;
import io.quarkus.arc.processor.BuildExtension;
import io.quarkus.arc.processor.BuiltinScope;
import jakarta.enterprise.inject.AmbiguousResolutionException;
import jakarta.enterprise.inject.Default;


/**
 * Checks entity fields with {@code @Sampling} and sampling entities - fields whose initial value
 * is {@code Source.of(...)}.
 * <ul>
 * <li>A field with {@code @Sampling} or a source must be read-only, a sensor or a binary
 * sensor.</li>
 * <li>A field with {@code @Sampling} must have a source.</li>
 * <li>A field with a source must have {@code @Sampling} with a positive period.</li>
 * <li>The sample must give the type of its source, so the sampler is a method reference or a
 * lambda with a typed parameter, written in the declaration.</li>
 * <li>Exactly one bean must answer a lookup of the source type with the default qualifier, after
 * the CDI rules for reserve beans and alternatives. The framework does this lookup at start.</li>
 * <li>The source bean must live as long as the application: {@code @Singleton},
 * {@code @ApplicationScoped} or {@code @Dependent}.</li>
 * </ul>
 * The compiler already checks that the sampler returns the value type of the entity, because
 * {@code State<T>} of the field fixes {@code T} of {@code Source.of}.
 */
final class SamplingEntityRules {

	/**
	 * Scopes of source beans that live as long as the application.
	 */
	private static final Set<DotName> LONG_LIVED_SCOPES = Set.of(
		BuiltinScope.SINGLETON.getName(),
		BuiltinScope.APPLICATION.getName(),
		BuiltinScope.DEPENDENT.getName());

	/**
	 * The default qualifier, which a lookup without qualifiers requires.
	 */
	private static final AnnotationInstance DEFAULT = AnnotationInstance
		.builder(Default.class)
		.build();

	private SamplingEntityRules() {
		// Utility.
	}

	/**
	 * Checks all entity fields and returns all problems found.
	 *
	 * @param entities the entities of all devices
	 * @param sampled the sampling entities
	 * @param context the validation context of ArC, which gives the beans
	 * @return Problems found, empty when the fields are valid
	 */
	static List<ModelException> check(
		final List<EntityBuildItem> entities,
		final List<SamplingEntityBuildItem> sampled,
		final ValidationContext context) {

		// A field of a superclass belongs to every device that extends it, so the same field comes
		// once per device. The rules depend only on the field, so each field is checked once.

		final var byField = sampled
			.stream()
			.collect(toMap(SamplingEntityBuildItem::field, identity(), SamplingEntityRules::first));

		final var fields = entities
			.stream()
			.filter(EntityBuildItem::isFieldEntity)
			.collect(toMap(EntityBuildItem::field, identity(), SamplingEntityRules::first, LinkedHashMap::new));

		final var errors = new ArrayList<ModelException>();

		fields
			.values()
			.forEach(entity -> errors.addAll(checkField(entity, byField, context)));

		return errors;
	}

	/**
	 * Checks one entity field.
	 *
	 * @param entity the entity field
	 * @param byField the sampling entities by field
	 * @param context the validation context of ArC, which gives the beans
	 * @return Problems found, empty when the field is valid
	 */
	private static List<ModelException> checkField(
		final EntityBuildItem entity,
		final Map<FieldInfo, SamplingEntityBuildItem> byField,
		final ValidationContext context) {

		final var field = entity.field();
		final var every = SensorPolicies.every(field);
		final var sample = byField.get(field);
		final var hasSample = sample != null;

		if (!hasSample && every.isEmpty()) {
			return List.of();
		}

		// A source or a period on an entity that takes commands is wrong in itself. The other
		// checks of such a field would only add noise.

		final var writable = checkReadOnly(entity);

		if (writable.isPresent()) {
			return List.of(writable.get());
		}
		if (!hasSample) {
			return List.of(SamplingEntityException.withoutSample(field, every.get()));
		}
		if (every.isEmpty()) {
			return List.of(SamplingEntityException.withoutSampling(field));
		}

		final var errors = new ArrayList<ModelException>();
		final var period = SamplingPeriods.parse(every.get());

		if (period.isEmpty()) {
			errors.add(SamplingEntityException.invalidPeriod(field, every.get()));
		}

		checkSource(sample, context).ifPresent(errors::add);

		return errors;
	}

	private static <T> T first(final T first, final T second) {
		return first;
	}

	/**
	 * Checks that the entity takes no commands. A sample would overwrite the value that a command
	 * has set.
	 *
	 * @param entity the entity with a source or a period
	 * @return Error, empty when the entity is read-only
	 */
	private static Optional<ModelException> checkReadOnly(final EntityBuildItem entity) {

		if (isReadOnlyEntity(entity)) {
			return Optional.empty();
		}

		final var annotation = entity
			.annotation()
			.name()
			.local();

		return Optional.of(SamplingEntityException.writable(entity.field(), annotation));
	}

	/**
	 * Checks that the application has exactly one bean that the sample can read.
	 *
	 * @param sample the sampling entity
	 * @param context the validation context of ArC, which gives the beans
	 * @return Error, empty when the source is correct
	 */
	private static Optional<ModelException> checkSource(
		final SamplingEntityBuildItem sample,
		final ValidationContext context) {

		final var field = sample.field();
		final var source = sample.source();

		// The scanner gives Object when the sample does not tell the source type: a lambda without
		// a parameter type, for example s -> true, or an argument not written in the declaration.
		// Every bean is an Object, so the source would be ambiguous at start.

		if (OBJECT.equals(source)) {
			return Optional.of(SamplingEntityException.untypedSampler(field));
		}

		// The framework looks up the source with Arc.container().instance(type), which uses the
		// default qualifier and gives nothing when more than one bean is left after the CDI rules.
		// The same resolution here moves both problems from the start to the build.

		final var resolver = context
			.get(BuildExtension.Key.DEPLOYMENT)
			.getBeanResolver();
		final var type = ClassType.create(source);
		final var beans = resolver.resolveBeans(type, DEFAULT);

		if (beans.isEmpty()) {
			return Optional.of(missing(field, source, context));
		}

		final BeanInfo bean;

		try {
			bean = resolver.resolveAmbiguity(beans);
		} catch (final AmbiguousResolutionException e) {
			return Optional.of(SamplingEntityException.ambiguousSource(field, source, names(beans)));
		}

		return checkScope(field, source, bean);
	}

	/**
	 * Checks that the source bean lives as long as the application.
	 *
	 * @param field the entity field
	 * @param source the type of the source
	 * @param bean the bean of this type
	 * @return Error, empty when the scope is correct
	 */
	private static Optional<ModelException> checkScope(final FieldInfo field, final DotName source, final BeanInfo bean) {

		// Ticks come outside any request or session, so a bean of such a scope has no active
		// context and each sample would fail. The framework keeps a @Dependent instance for the
		// whole run, so it lives as long as the application too.

		final var scope = bean
			.getScope()
			.getDotName();

		if (LONG_LIVED_SCOPES.contains(scope)) {
			return Optional.empty();
		}

		final var name = bean
			.getBeanClass()
			.withoutPackagePrefix();

		return Optional.of(SamplingEntityException.shortLivedSource(field, source, name, scope.withoutPackagePrefix()));
	}

	private static ModelException missing(final FieldInfo field, final DotName source, final ValidationContext context) {

		// Each call of beans() gives a new stream, and a stream can be used only once.

		final var isQualified = !context
			.beans()
			.withBeanType(source)
			.isEmpty();

		if (isQualified) {
			return SamplingEntityException.qualifiedSource(field, source);
		}

		return SamplingEntityException.missingSource(field, source);
	}

	private static List<String> names(final Set<BeanInfo> beans) {
		return beans
			.stream()
			.map(bean -> bean
				.getBeanClass()
				.withoutPackagePrefix())
			.sorted()
			.toList();
	}
}
