import { computed, defineComponent, inject, ref } from 'vue';

import { SEND_COMMAND } from '../devices.js';

/**
 * Field of a writable number. While the user types, it shows the typed text. After the command is
 * sent, it shows the requested value until the application answers, so the next step of an arrow
 * key starts from the last step. In all other cases it shows the value that the application has.
 */
export const NumberControl = defineComponent({
	props: {
		device: { type: Object, required: true },
		entity: { type: Object, required: true }
	},
	setup(props) {

		const sendCommand = inject(SEND_COMMAND);
		const typed = ref(null);
		const text = computed(() => typed.value ?? props.entity.requested ?? props.entity.value ?? '');

		function onInput({ target }) {
			typed.value = target.value;
		}

		function onChange({ target }) {

			// The browser gives an empty text for an empty field and for a text that is no number.

			if (target.value !== '') {
				sendCommand(props.device, props.entity, target.value);
			}

			forget();
		}

		function forget() {
			typed.value = null;
		}

		return { text, onInput, onChange, forget };
	},
	template: `
		<label class="cell">
			<input
				type="number"
				:value="text"
				:min="entity.min"
				:max="entity.max"
				:step="entity.step ?? 'any'"
				@input="onInput"
				@change="onChange"
				@blur="forget">
			<span class="dim">{{ entity.unit }}</span>
		</label>
	`
});
