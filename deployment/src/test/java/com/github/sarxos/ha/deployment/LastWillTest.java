package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.eclipse.microprofile.config.Config;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.mqtt.Topics;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.config.PropertiesConfigSource;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.reactive.messaging.ClientCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSessionOptions;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;


/**
 * The last will {@code offline} belongs only to the Home Assistant channels. The connector gives
 * the customizers the options of every MQTT channel, and the application can have its own channels
 * to another broker. The testing connector does not call customizers, so the test does it.
 */
class LastWillTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(TestBoiler.class));

	@Inject
	@Any
	Instance<ClientCustomizer<MqttClientSessionOptions>> customizers;

	@Inject
	Topics topics;

	@Test
	void test_setsLastWillOfHomeAssistantChannel() {

		final var options = customize("ha-out", Map.of("client-options-name", "ha-mqtt"));

		assertThat(options.getWillTopic()).isEqualTo(topics.availability());
		assertThat(options.getWillMessageBytes()).hasToString("offline");
		assertThat(options.isWillRetain()).isTrue();
	}

	@Test
	void test_leavesOtherChannelsAsTheyAre() {
		assertThat(customize("meter", Map.of()).getWillTopic()).isNull();
		assertThat(customize("meter", Map.of("client-options-name", "meter")).getWillTopic()).isNull();
	}

	/**
	 * Gives new client options to every customizer, as the connector does for a channel.
	 *
	 * @param channel name of the channel
	 * @param properties configuration of the channel
	 * @return The options after all customizers
	 */
	private MqttClientSessionOptions customize(
		final String channel,
		final Map<String, String> properties) {

		final var options = new MqttClientSessionOptions();
		final var config = config(properties);

		customizers.forEach(customizer -> customizer.customize(channel, config, options));

		return options;
	}

	private static Config config(final Map<String, String> properties) {
		return new SmallRyeConfigBuilder()
			.withSources(new PropertiesConfigSource(properties, "channel", 100))
			.build();
	}
}
