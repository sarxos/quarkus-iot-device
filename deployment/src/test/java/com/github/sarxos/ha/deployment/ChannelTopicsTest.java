package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;
import com.github.sarxos.ha.mqtt.Topics;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * The channels subscribe to topics that the extension builds from the configuration with
 * expressions in {@code META-INF/microprofile-config.properties}. An expression has a default, so a
 * wrong key in it gives no error. The application would then publish under the configured root, but
 * listen under the default one. This test sets both parts of the topics and compares the channels
 * with {@link Topics}, which reads the same settings in a typed way.
 */
class ChannelTopicsTest {

	private static final String CONFIG = """
		quarkus.iot-device.mqtt.root = yard
		quarkus.iot-device.home-assistant.discovery-prefix = discovery
		""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	@ConfigProperty(name = "mp.messaging.incoming.ha-commands.topic")
	String commands;

	@ConfigProperty(name = "mp.messaging.incoming.ha-restore.topic")
	String states;

	@ConfigProperty(name = "mp.messaging.incoming.ha-status.topic")
	String status;

	@ConfigProperty(name = "mp.messaging.incoming.ha-discovery.topic")
	String discovery;

	@Inject
	Topics topics;

	@Test
	void test_channelsOfDevicesUseConfiguredRoot() {
		assertThat(commands).isEqualTo("yard/+/+/set");
		assertThat(states)
			.isEqualTo("yard/+/+/state")
			.isEqualTo(topics.states());
	}

	@Test
	void test_channelsOfHomeAssistantUseConfiguredPrefix() {
		assertThat(status).isEqualTo("discovery/status");
		assertThat(discovery).isEqualTo("discovery/+/+/+/config");
	}
}
