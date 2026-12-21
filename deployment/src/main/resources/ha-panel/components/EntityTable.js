import { defineComponent } from 'vue';

import { formatDetails } from '../format.js';
import { EntityValue } from './EntityValue.js';
import { KindBadge } from './KindBadge.js';

/**
 * Entities of one device, one row for each entity.
 */
export const EntityTable = defineComponent({
	components: { EntityValue, KindBadge },
	props: {
		device: { type: Object, required: true }
	},
	setup() {
		return { formatDetails };
	},
	template: `
		<table class="entities">
			<thead>
				<tr>
					<th>Entity</th>
					<th>Kind</th>
					<th>Value</th>
					<th>Details</th>
					<th>Last change by</th>
				</tr>
			</thead>
			<tbody>
				<tr v-for="entity in device.entities" :key="entity.id">
					<td>
						{{ entity.name }}
						<code class="dim">{{ entity.id }}</code>
					</td>
					<td><KindBadge :entity="entity" /></td>
					<td><EntityValue :device="device" :entity="entity" /></td>
					<td class="dim">{{ formatDetails(entity) }}</td>
					<td class="dim">{{ entity.source }}</td>
				</tr>
			</tbody>
		</table>
	`
});
