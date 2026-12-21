import { computed, defineComponent } from 'vue';

import { formatValue, hasValue } from '../format.js';
import { NumberControl } from './NumberControl.js';
import { SwitchControl } from './SwitchControl.js';

/** Controls for writable entities, by kind. Other kinds only show their value. */
const CONTROLS = {
	number: NumberControl,
	switch: SwitchControl
};

/**
 * Value of an entity. A writable switch or number has a control, any other entity shows text.
 */
export const EntityValue = defineComponent({
	props: {
		device: { type: Object, required: true },
		entity: { type: Object, required: true }
	},
	setup(props) {
		return {
			control: computed(() => props.entity.writable ? CONTROLS[props.entity.kind] : undefined),
			formatValue,
			hasValue
		};
	},
	template: `
		<span class="cell">
			<component v-if="control" :is="control" :device="device" :entity="entity" />
			<span v-else-if="hasValue(entity)">{{ formatValue(entity.value) }} {{ entity.unit }}</span>
			<span v-else class="dim">no value yet</span>
			<span v-if="entity.overridden" class="badge warning">overridden</span>
		</span>
	`
});
