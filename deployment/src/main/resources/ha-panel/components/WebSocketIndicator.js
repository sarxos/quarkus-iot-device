import { defineComponent } from 'vue';

/**
 * State of the connection between the panel and the application. Each state has its own shape and
 * motion, so it does not depend on the color only:
 * - open - green arrows that go up and down, like the messages,
 * - connecting - yellow arrows that blink, while the panel waits for the application,
 * - closed - red arrows, crossed out, until the next attempt.
 */
export const WebSocketIndicator = defineComponent({
	props: {
		state: { type: String, required: true }
	},
	template: `
		<span
			class="indicator"
			:data-state="state"
			:title="'Connection to the application - ' + state"
			role="status">
			<svg class="indicator-icon ws-icon" viewBox="0 0 24 24" aria-hidden="true">
				<path class="ws-arrow ws-up" d="M8 20V4M4.5 7.5 8 4l3.5 3.5" />
				<path class="ws-arrow ws-down" d="M16 4v16M12.5 16.5 16 20l3.5-3.5" />
				<path v-if="state === 'closed'" class="indicator-cross" d="M3 21 21 3" />
			</svg>
			WS
			<span class="visually-hidden">{{ state }}</span>
		</span>
	`
});
