package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.sarxos.ha.ws.Messages;

import io.quarkus.builder.BuildChainBuilder;
import io.quarkus.builder.BuildContext;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import io.quarkus.test.QuarkusExtensionTest;


/**
 * The extension finds Jackson DTOs in the index and registers them for reflection, with
 * constructors and methods, so Jackson works in a native image without {@code reflect-config.json}.
 * Both the DTOs of the extension and the DTOs of the application are found.
 * <p>
 * The check runs as an extra build step that reads the registrations. A failed check fails the
 * build, and then the test fails too.
 */
class ReflectionTest {

	private static final String FEATURE = "reflection-check";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(GreetingDto.class))
		.addBuildChainCustomizer(ReflectionTest::addCheck);

	@Test
	void test_registersDtosForReflection() {
		// The build step below did the check, so the started application is the proof.
	}

	private static void addCheck(final BuildChainBuilder chain) {
		chain
			.addBuildStep(ReflectionTest::check)
			.consumes(ReflectiveClassBuildItem.class)
			.produces(FeatureBuildItem.class)
			.build();
	}

	private static void check(final BuildContext context) {

		final var registrations = context.consumeMulti(ReflectiveClassBuildItem.class);
		final var expected = List.of(
			Messages.RequestDto.class,
			Messages.SnapshotDto.class,
			Messages.AcceptedDto.class,
			Messages.PongDto.class,
			Messages.DeviceDto.class,
			Messages.EntityDto.class,
			Messages.UpdateDto.class,
			Messages.RejectedDto.class,
			Messages.QueuedDto.class,
			GreetingDto.class);

		for (final var type : expected) {
			assertThat(isRegistered(registrations, type))
				.as(() -> type + " is not registered for reflection")
				.isTrue();
		}

		context.produce(new FeatureBuildItem(FEATURE));
	}

	private static boolean isRegistered(final List<ReflectiveClassBuildItem> registrations, final Class<?> type) {

		final var name = type.getName();

		return registrations
			.stream()
			.filter(ReflectiveClassBuildItem::isConstructors)
			.filter(ReflectiveClassBuildItem::isMethods)
			.anyMatch(registration -> registration.getClassNames().contains(name));
	}

	/**
	 * DTO of the application, found only by its Jackson annotation.
	 *
	 * @param text the greeting
	 */
	record GreetingDto(@JsonProperty("text") String text) {}
}
