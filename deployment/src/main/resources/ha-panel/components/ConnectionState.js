import { defineComponent } from 'vue';

/**
 * State of the connection to the application - connecting, open or closed.
 */
export const ConnectionState = defineComponent({
	props: {
		state: { type: String, required: true }
	},
	template: `<span class="connection" :data-state="state" role="status">{{ state }}</span>`
});
