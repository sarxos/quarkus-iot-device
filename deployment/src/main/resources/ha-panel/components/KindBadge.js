import { defineComponent } from 'vue';

/**
 * Kind of an entity and whether Home Assistant can write its value.
 */
export const KindBadge = defineComponent({
	props: {
		entity: { type: Object, required: true }
	},
	template: `
		<span class="cell">
			<span class="badge">{{ entity.kind }}</span>
			<span class="dim">{{ entity.writable ? 'writable' : 'read only' }}</span>
		</span>
	`
});
