import { defineComponent, provide } from 'vue';

import { isInDevUi } from '../dev-ui.js';
import { SEND_COMMAND, useDevices } from '../devices.js';
import { DeviceCard } from './DeviceCard.js';
import { MqttIndicator } from './MqttIndicator.js';
import { Toasts } from './Toasts.js';
import { WebSocketIndicator } from './WebSocketIndicator.js';

/**
 * The whole panel. The Dev UI has its own page title, so the panel hides its title there.
 */
export const App = defineComponent({
	components: { DeviceCard, MqttIndicator, Toasts, WebSocketIndicator },
	props: {
		connection: { type: Object, required: true }
	},
	setup({ connection }) {

		const { devices, isLoaded, connectionState, mqttState, sendCommand } = useDevices(connection);

		provide(SEND_COMMAND, sendCommand);

		return { devices, isLoaded, connectionState, mqttState, isInDevUi };
	},
	template: `
		<header class="top">
			<h1 v-if="!isInDevUi">Devices</h1>
			<WebSocketIndicator :state="connectionState" />
			<MqttIndicator :state="mqttState" />
		</header>
		<main>
			<p v-if="!isLoaded" class="dim">Waiting for devices.</p>
			<p v-else-if="devices.length === 0" class="dim">The application has no devices.</p>
			<DeviceCard v-for="device in devices" :key="device.id" :device="device" />
		</main>
		<Toasts />
	`
});
