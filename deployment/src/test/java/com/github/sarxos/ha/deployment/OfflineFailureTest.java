package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.mqtt.MqttClientSessionCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSession;
import jakarta.enterprise.context.BeforeDestroyed;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.spi.BeanManager;
import jakarta.inject.Inject;


/**
 * Publishing {@code offline} can fail when the application stops. The failure must stay in the
 * observer, because CDI does not call the next observers after an exception, and they can belong to
 * the application.
 */
class OfflineFailureTest {

	private static final String UPDATER = "com.github.sarxos.ha.mqtt.AvailabilityUpdater";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(TestBoiler.class));

	@Inject
	@Any
	Instance<MqttClientSessionCustomizer> customizers;

	@Inject
	BeanManager beans;

	@Test
	void test_keepsFailureAwayFromOtherObservers() {

		final var session = failingSession();
		final var event = new Object();
		final var observers = beans
			.resolveObserverMethods(event, BeforeDestroyed.Literal.APPLICATION)
			.stream()
			.filter(observer -> UPDATER.equals(observer.getBeanClass().getName()))
			.toList();

		customizers.forEach(customizer -> customizer.customize(session));

		assertThat(observers).hasSize(1);
		assertThatCode(() -> observers.getFirst().notify(event)).doesNotThrowAnyException();
	}

	/**
	 * Creates an MQTT session that fails when somebody asks for its state.
	 *
	 * @return The session
	 */
	private static MqttClientSession failingSession() {
		return (MqttClientSession) Proxy.newProxyInstance(
			MqttClientSession.class.getClassLoader(),
			new Class<?>[] { MqttClientSession.class },
			(proxy, method, _) -> {

				if ("getSubscriptionState".equals(method.getName())) {
					throw new IllegalStateException("The session is broken");
				}

				return method
					.getReturnType()
					.isInstance(proxy) ? proxy : null;
			});
	}
}
