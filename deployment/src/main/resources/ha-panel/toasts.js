import { reactive, readonly } from 'vue';

/** Time that a message stays on the page, in milliseconds. */
const DURATION = 6000;

const list = reactive([]);

/** Timers that remove the messages, by identifier of the message. */
const timers = new Map();

let nextId = 0;

/** Messages on the page now, the oldest first. */
export const toasts = readonly(list);

/**
 * Shows an error message for a few seconds.
 *
 * @param {string} text the message
 */
export function showError(text) {
	show('error', text);
}

/**
 * Shows a message that is not an error, for a few seconds.
 *
 * @param {string} text the message
 */
export function showInfo(text) {
	show('info', text);
}

/**
 * Shows a message. When the page already has the same message, for example after every step of an
 * arrow key without a connection, that message only stays longer.
 */
function show(level, text) {

	const same = list.find(toast => toast.level === level && toast.text === text);

	if (same) {
		dismissLater(same.id);
		return;
	}

	const id = nextId++;

	list.push({ id, level, text });
	dismissLater(id);
}

function dismissLater(id) {
	clearTimeout(timers.get(id));
	timers.set(id, setTimeout(() => dismiss(id), DURATION));
}

/**
 * Removes a message from the page.
 *
 * @param {number} id the identifier of the message
 */
export function dismiss(id) {

	clearTimeout(timers.get(id));
	timers.delete(id);

	const index = list.findIndex(toast => toast.id === id);

	if (index >= 0) {
		list.splice(index, 1);
	}
}
