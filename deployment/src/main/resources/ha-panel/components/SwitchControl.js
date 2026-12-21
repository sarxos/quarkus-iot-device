import { computed, defineComponent, inject } from 'vue';

import { SEND_COMMAND } from '../devices.js';
import { formatValue, hasValue } from '../format.js';

/** Value of a switch that is on, in wire format. */
const ON = formatValue(true);

/**
 * Checkbox of a writable switch. After a click it shows the requested value until the application
 * answers, so a second quick click asks for the opposite value. In all other cases it shows the
 * value that the application has, so a rejected command leaves no wrong state. A switch without a
 * value is neither on nor off.
 */
export const SwitchControl = defineComponent({
	props: {
		device: { type: Object, required: true },
		entity: { type: Object, required: true }
	},
	setup(props) {

		const sendCommand = inject(SEND_COMMAND);
		const isRequested = computed(() => props.entity.requested !== undefined);
		const isOn = computed(() => isRequested.value ? props.entity.requested === ON : props.entity.value === true);
		const isUnknown = computed(() => !isRequested.value && !hasValue(props.entity));
		const text = computed(() => isUnknown.value ? 'no value yet' : formatValue(isOn.value));

		function onChange({ target }) {

			sendCommand(props.device, props.entity, formatValue(target.checked));

			// The browser already moved the checkbox. When the command was not sent, the entity did
			// not change, so Vue does not draw the checkbox again.

			target.checked = isOn.value;
			target.indeterminate = isUnknown.value;
		}

		return { isOn, isUnknown, text, onChange };
	},
	template: `
		<label class="cell">
			<input
				type="checkbox"
				role="switch"
				:checked="isOn"
				:indeterminate="isUnknown"
				@change="onChange">
			<span :class="{ dim: isUnknown }">{{ text }}</span>
		</label>
	`
});
