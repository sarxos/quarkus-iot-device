import { defineComponent } from 'vue';

import { dismiss, toasts } from '../toasts.js';

/**
 * Messages in the corner of the page. A click removes a message.
 */
export const Toasts = defineComponent({
	setup() {
		return { toasts, dismiss };
	},
	template: `
		<TransitionGroup name="toast" tag="div" class="toasts" role="alert">
			<button
				v-for="toast in toasts"
				:key="toast.id"
				type="button"
				class="toast"
				:data-level="toast.level"
				@click="dismiss(toast.id)">
				{{ toast.text }}
			</button>
		</TransitionGroup>
	`
});
