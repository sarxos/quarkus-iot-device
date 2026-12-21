import { defineComponent } from 'vue';

/**
 * Tag with a label and a value, for example Model | EX-004-LG. The label shows what the value
 * means. A tag without a value does not show.
 */
export const LabelTag = defineComponent({
	props: {
		label: { type: String, required: true },
		value: { type: String, default: undefined }
	},
	template: `
		<span v-if="value" class="tag">
			<span class="tag-label">{{ label }}</span>
			<span class="tag-value">{{ value }}</span>
		</span>
	`
});
