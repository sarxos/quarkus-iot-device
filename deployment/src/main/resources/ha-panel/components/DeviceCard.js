import { computed, defineComponent } from 'vue';

import { formatCount } from '../format.js';
import { DeviceIcon } from './DeviceIcon.js';
import { EntityTable } from './EntityTable.js';
import { IdeLink } from './IdeLink.js';
import { LabelTag } from './LabelTag.js';

/**
 * One device - a header with its description and a table with its entities. In production the
 * application does not tell the class of the device, so the header has none.
 */
export const DeviceCard = defineComponent({
	components: { DeviceIcon, EntityTable, IdeLink, LabelTag },
	props: {
		device: { type: Object, required: true }
	},
	setup(props) {
		return {
			count: computed(() => formatCount(props.device.entities.length))
		};
	},
	template: `
		<section class="device">
			<header class="device-header">
				<DeviceIcon :changedAt="device.changedAt" />
				<h2>{{ device.name }}</h2>
				<code class="device-id">{{ device.id }}</code>
				<LabelTag label="Manufacturer" :value="device.manufacturer" />
				<LabelTag label="Model" :value="device.model" />
				<div class="device-meta">
					<template v-if="device.bean_class">
						<IdeLink :className="device.bean_class" />
						<span class="separator"></span>
					</template>
					<span>{{ count }}</span>
				</div>
			</header>
			<EntityTable :device="device" />
		</section>
	`
});
