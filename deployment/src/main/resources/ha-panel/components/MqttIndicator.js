import { defineComponent } from 'vue';

/**
 * State of the connection between the application and the MQTT broker. It is one for all devices.
 * Each state has its own shape, so it does not depend on the color only:
 * - connected - green waves that go out from the dot,
 * - disconnected - red waves, crossed out,
 * - unknown - gray waves with a question mark, while the panel has no connection to the
 *   application, because only the application knows the state.
 */
export const MqttIndicator = defineComponent({
	props: {
		state: { type: String, required: true }
	},
	template: `
		<span
			class="indicator"
			:data-state="state"
			:title="'MQTT broker - ' + state"
			role="status">
			<svg class="indicator-icon mqtt-icon" viewBox="0 0 24 24" aria-hidden="true">
				<circle class="mqtt-dot" cx="5" cy="19" r="2" />
				<path class="mqtt-wave" d="M4 12a8 8 0 0 1 8 8" />
				<path class="mqtt-wave" d="M4 5a15 15 0 0 1 15 15" />
				<path v-if="state === 'disconnected'" class="indicator-cross" d="M3 21 21 3" />
				<g v-if="state === 'unknown'" class="indicator-question">
					<circle cx="18" cy="6" r="5.5" />
					<path d="M16.2 4.8a1.9 1.9 0 1 1 2.6 1.8c-.5.2-.8.6-.8 1.1" />
					<circle class="indicator-question-dot" cx="18" cy="9.6" r=".4" />
				</g>
			</svg>
			MQTT
			<span class="visually-hidden">{{ state }}</span>
		</span>
	`
});
