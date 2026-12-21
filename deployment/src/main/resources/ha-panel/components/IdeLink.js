import { defineComponent } from 'vue';

import { isInDevUi, openInIde } from '../dev-ui.js';

/**
 * Name of a class. Inside the Dev UI a click opens the class in the IDE.
 */
export const IdeLink = defineComponent({
	props: {
		className: { type: String, required: true }
	},
	setup() {
		return { isInDevUi, openInIde };
	},
	template: `
		<button
			v-if="isInDevUi"
			type="button"
			class="ide-link"
			title="Open in the IDE"
			@click="openInIde(className)">
			<code>{{ className }}</code>
		</button>
		<code v-else>{{ className }}</code>
	`
});
