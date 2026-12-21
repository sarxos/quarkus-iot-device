/** Shortest wait before a new connection, in milliseconds. */
const MIN_RETRY = 1000;

/** Longest wait before a new connection, in milliseconds. */
const MAX_RETRY = 10000;

/** Time without any message before the panel asks whether the application is there. */
const PING_DELAY = 5000;

/** Time that the application has for an answer, or for a new connection to open. */
const ANSWER_TIME = 5000;

/** Types of messages that become events. */
const EVENTS = ['snapshot', 'changed', 'accepted', 'rejected', 'queued', 'mqtt'];

/**
 * Connection to the WebSocket endpoint of the extension (DeviceWebSocket). It connects again
 * after every disconnect, with a wait that grows up to MAX_RETRY. Every message becomes an event
 * with the message in its detail.
 *
 * A network that fails, for example a device without power, does not close a WebSocket. The
 * browser then shows it as open for many minutes. So after a quiet time the connection sends a
 * ping, and without an answer it counts as closed.
 *
 * Events:
 * - snapshot - all devices with entities and values, after every new connection,
 * - changed - a new value of one entity,
 * - accepted - a command that took effect, with the current value,
 * - rejected - a command that the application refused, with the reason and the current value,
 * - queued - a command that waits, because the device still restores its values after a restart,
 *   accepted or rejected comes later,
 * - mqtt - the application connected to the MQTT broker, or lost it,
 * - state - the connection is now connecting, open or closed.
 */
export class DeviceConnection extends EventTarget {

	#path;
	#ws = null;
	#listeners = null;
	#timer;
	#retry = MIN_RETRY;

	/**
	 * @param {string} path the path of the endpoint, for example /ws/device
	 */
	constructor(path) {
		super();
		this.#path = path;
	}

	/**
	 * Opens the connection and keeps it open.
	 */
	open() {

		const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';

		this.#ws = new WebSocket(`${protocol}//${location.host}${this.#path}`);
		this.#listeners = new AbortController();

		const { signal } = this.#listeners;

		this.#ws.addEventListener('open', () => this.#onOpen(), { signal });
		this.#ws.addEventListener('close', () => this.#close(), { signal });
		this.#ws.addEventListener('message', event => this.#onMessage(event), { signal });

		this.#expectAnswer();
		this.#emit('state', 'connecting');
	}

	/**
	 * Sends a command for one entity. The answer comes as an event - accepted, rejected or queued.
	 *
	 * @param {string} device the device identifier
	 * @param {string} entity the entity identifier
	 * @param {string} value the value as Home Assistant sends it, for example ON or 42.5
	 * @returns {boolean} false when there is no connection, then the command is not sent
	 */
	command(device, entity, value) {

		if (this.#ws?.readyState !== WebSocket.OPEN) {
			return false;
		}

		this.#send({ device, entity, value });

		return true;
	}

	#onOpen() {
		this.#retry = MIN_RETRY;
		this.#pingLater();
		this.#emit('state', 'open');
	}

	#onMessage(event) {

		const message = JSON.parse(event.data);

		// Any message shows that the application is there.

		this.#pingLater();

		if (message.type === 'pong') {
			return;
		}
		if (!EVENTS.includes(message.type)) {
			console.warn('Unknown message from the Home Assistant extension', message);
			return;
		}

		this.#emit(message.type, message);
	}

	#pingLater() {
		this.#wait(PING_DELAY, () => {
			this.#send({ type: 'ping' });
			this.#expectAnswer();
		});
	}

	#expectAnswer() {
		this.#wait(ANSWER_TIME, () => this.#close());
	}

	/**
	 * Runs the action after a time. The connection waits only for one thing at once, so a new wait
	 * replaces the last one.
	 */
	#wait(time, action) {
		clearTimeout(this.#timer);
		this.#timer = setTimeout(action, time);
	}

	/**
	 * Ends this connection and plans the next one. A browser reports the end of a lost connection
	 * late, so the listeners go away first, and then the late event does not count.
	 */
	#close() {

		this.#listeners.abort();
		this.#ws.close();
		this.#ws = null;

		this.#emit('state', 'closed');
		this.#wait(this.#retry, () => this.open());
		this.#retry = Math.min(this.#retry * 2, MAX_RETRY);
	}

	#send(message) {
		this.#ws.send(JSON.stringify(message));
	}

	#emit(type, detail) {
		this.dispatchEvent(new CustomEvent(type, { detail }));
	}
}
