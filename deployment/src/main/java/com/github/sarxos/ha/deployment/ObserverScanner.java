package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY;
import static com.github.sarxos.ha.deployment.HaDotNames.OBSERVES;
import static com.github.sarxos.ha.deployment.HaDotNames.OBSERVES_ASYNC;
import static org.jboss.jandex.AnnotationTarget.Kind.METHOD_PARAMETER;

import java.util.List;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.api.Entity;


/**
 * Finds observers of the changes of single entities.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ObserverScanner {

	private ObserverScanner() {
		// Util.
	}

	/**
	 * Finds all observer parameters qualified with {@link Entity}, for
	 * example {@code @Observes @Entity("pump") Changed<Boolean> change}.
	 *
	 * @param index the index of the application
	 * @return One build item per qualified observer parameter
	 */
	static List<EntityObserverBuildItem> scan(final IndexView index) {
		return index
			.getAnnotations(ENTITY)
			.stream()
			.filter(ObserverScanner::isOnParameter)
			.filter(ObserverScanner::isOnObservedEvent)
			.map(ObserverScanner::observer)
			.toList();
	}

	private static boolean isOnParameter(final AnnotationInstance annotation) {
		return annotation
			.target()
			.kind() == METHOD_PARAMETER;
	}

	private static boolean isOnObservedEvent(final AnnotationInstance annotation) {

		final var parameter = annotation
			.target()
			.asMethodParameter();

		if (parameter.hasDeclaredAnnotation(OBSERVES)) {
			return true;
		}

		return parameter.hasDeclaredAnnotation(OBSERVES_ASYNC);
	}

	private static EntityObserverBuildItem observer(final AnnotationInstance annotation) {

		final var parameter = annotation
			.target()
			.asMethodParameter();
		final var entityId = annotation
			.value()
			.asString();

		return new EntityObserverBuildItem(parameter, entityId);
	}
}
