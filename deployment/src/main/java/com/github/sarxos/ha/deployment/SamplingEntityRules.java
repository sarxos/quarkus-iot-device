package com.github.sarxos.ha.deployment;

import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;
import static org.apache.commons.lang3.StringUtils.isBlank;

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
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.errors.SamplingEntityException;
import com.github.sarxos.ha.runtime.EntityKind;

import io.quarkus.arc.processor.BeanDeploymentValidator.ValidationContext;
import io.quarkus.arc.processor.BeanInfo;
import io.quarkus.arc.processor.BuildExtension;
import io.quarkus.arc.processor.BuiltinScope;
import jakarta.enterprise.inject.AmbiguousResolutionException;
import jakarta.enterprise.inject.Default;


/**
 * Checks entity fields with {@code every} and sampling entities - fields whose initial value is
 * {@code Sample.of(...)}.
 * <ul>
 * <li>A field with {@code every} must be sampled.</li>
 * <li>A sampling entity must have a valid {@code every}.</li>
 * <li>A sampling entity must be read-only, a sensor or a binary sensor.</li>
 * <li>The sample must give the type of its source, so the sampler is a method reference or a
 * lambda with a typed parameter, written in the declaration.</li>
 * <li>Exactly one bean must answer a lookup of the source type with the default qualifier, after
 * the CDI rules for reserve beans and alternatives. The framework does this lookup at start.</li>
 * <li>The source bean must live as long as the application: {@code @Singleton},
 * {@code @ApplicationScoped} or {@code @Dependent}.</li>
 * </ul>
 * The compiler already checks that the sampler returns the value type of the entity, because
 * {@code State<T>} of the field fixes {@code T} of {@code Sample.of}.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SamplingEntityRules {

	/**
	 * Type of the parameter of a lambda written without a type.
	 */
	private static final DotName OBJECT = DotName.createSimple(Object.class);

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
	 * @param index the index holding the annotation classes
	 * @param entities the entities of all devices
	 * @param sampled the sampling entities
	 * @param context the validation context of ArC, which gives the beans
	 * @return Problems found, empty when the fields are valid
	 */
	static List<ModelException> check(
		final IndexView index,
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
			.filter(EntityBuildItem::isField)
			.collect(toMap(EntityBuildItem::field, identity(), SamplingEntityRules::first, LinkedHashMap::new));

		final var errors = new ArrayList<ModelException>();

		fields
			.values()
			.forEach(entity -> errors.addAll(check(index, entity, byField, context)));

		return errors;
	}

	private static List<ModelException> check(
		final IndexView index,
		final EntityBuildItem entity,
		final Map<FieldInfo, SamplingEntityBuildItem> byField,
		final ValidationContext context) {

		final var field = entity.field();
		final var every = EntityAttributes
			.of(entity.annotation(), index)
			.every();
		final var sample = byField.get(field);

		if (sample == null && isBlank(every)) {
			return List.of();
		}
		if (sample == null) {
			return List.of(SamplingEntityException.withoutSample(field, every));
		}

		final var errors = new ArrayList<ModelException>();

		if (SamplingPeriods.parse(every).isEmpty()) {
			errors.add(SamplingEntityException.invalidPeriod(field, every));
		}

		writable(entity).ifPresent(errors::add);
		source(sample, context).ifPresent(errors::add);

		return errors;
	}

	private static <T> T first(final T first, final T second) {
		return first;
	}

	private static Optional<ModelException> writable(final EntityBuildItem entity) {

		final var kind = entity.kind();
		final var isReadOnly = kind == EntityKind.SENSOR || kind == EntityKind.BINARY_SENSOR;

		if (isReadOnly) {
			return Optional.empty();
		}

		final var annotation = entity
			.annotation()
			.name()
			.local();

		return Optional.of(SamplingEntityException.writable(entity.field(), annotation));
	}

	private static Optional<ModelException> source(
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

		return scope(field, source, bean);
	}

	private static Optional<ModelException> scope(final FieldInfo field, final DotName source, final BeanInfo bean) {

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
