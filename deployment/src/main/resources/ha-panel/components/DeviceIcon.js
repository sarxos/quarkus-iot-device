import { defineComponent, onUnmounted, ref, useTemplateRef, watch } from 'vue';

/**
 * Time that the icon stays lit after the last change, in milliseconds. It is longer than the usual
 * time between changes, so a busy device stays lit and does not blink.
 */
const LIT_TIME = 1500;

/**
 * Time between two rings of a device that stays lit, in milliseconds. Without it a busy device
 * shows the ring only once.
 */
const RING_PERIOD = 10000;

/**
 * Icon of a device. It lights up after every change of a value, and the first change also sends a
 * ring out from the icon. The ring does not show when the user asks for less motion.
 */
export const DeviceIcon = defineComponent({
	props: {
		changedAt: { type: Number, default: undefined }
	},
	setup(props) {

		const isLit = ref(false);
		const ring = useTemplateRef('ring');

		let timer;
		let ringAt = -Infinity;

		watch(() => props.changedAt, changedAt => {

			// A new snapshot has no time of the last change.

			if (changedAt === undefined) {
				return;
			}

			const isRingDue = !isLit.value || changedAt - ringAt >= RING_PERIOD;

			if (isRingDue) {
				ringAt = changedAt;
				sendRing(ring.value);
			}

			isLit.value = true;

			clearTimeout(timer);

			timer = setTimeout(() => {
				isLit.value = false;
			}, LIT_TIME);
		});

		onUnmounted(() => clearTimeout(timer));

		return { isLit };
	},
	template: `
		<span class="icon-box" :class="{ lit: isLit }">
			<svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
				<rect x="7" y="7" width="10" height="10" rx="1.5" />
				<path d="M9 3v4M12 3v4M15 3v4M9 17v4M12 17v4M15 17v4M3 9h4M3 12h4M3 15h4M17 9h4M17 12h4M17 15h4" />
			</svg>
			<span ref="ring" class="ring"></span>
		</span>
	`
});

function sendRing(element) {

	const isMotionReduced = window
		.matchMedia('(prefers-reduced-motion: reduce)')
		.matches;

	if (isMotionReduced) {
		return;
	}

	element.animate([
		{ opacity: 0.8, transform: 'scale(1)' },
		{ opacity: 0, transform: 'scale(1.8)' }
	], {
		duration: 800,
		easing: 'ease-out'
	});
}
