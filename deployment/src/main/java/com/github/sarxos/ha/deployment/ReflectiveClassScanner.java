package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.JACKSON_PACKAGES;

import java.util.List;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;

import com.fasterxml.jackson.annotation.JsonProperty;


/**
 * Finds classes that Jackson reads and writes with reflection. A native image keeps reflection data
 * only for registered classes. Without registration Jackson sees no fields and no constructors
 * there.
 * <p>
 * Found class is a DTO where the class itself or one of its members has a Jackson annotation. Every
 * DTO sent over WebSocket or REST should have {@link JsonProperty} on all its components (shame on
 * the author if it doesn't), so all of them are found this way. MQTT discovery payloads are maps
 * and lists, which Jackson handles without reflection.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ReflectiveClassScanner {

	private ReflectiveClassScanner() {
		// Yet another utility class.
	}

	/**
	 * Finds all classes in the index that have a Jackson annotation on the class or on a member
	 * (field, method, record component or parameter).
	 *
	 * @param index the index of the application
	 * @return Binary names of the classes, sorted
	 */
	static List<String> scan(final IndexView index) {
		return index
			.getKnownClasses()
			.stream()
			.filter(ReflectiveClassScanner::isJacksonAnnotated)
			.map(ClassInfo::name)
			.map(DotName::toString)
			.sorted()
			.toList();
	}

	private static boolean isJacksonAnnotated(final ClassInfo type) {
		return type
			.annotationsMap()
			.keySet()
			.stream()
			.anyMatch(ReflectiveClassScanner::isJacksonAnnotation);
	}

	private static boolean isJacksonAnnotation(final DotName annotation) {

		final var packageName = annotation.packagePrefixName();
		final var isJackson = JACKSON_PACKAGES.contains(packageName);

		return isJackson;
	}
}
