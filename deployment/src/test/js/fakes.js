/**
 * WebSocket without a network. A test opens it, sends messages from the application, and reads
 * what the panel sent. The last created one is in FakeWebSocket.last.
 */
export class FakeWebSocket extends EventTarget {

	static CONNECTING = 0;
	static OPEN = 1;
	static CLOSED = 3;

	static last;
	static count = 0;

	readyState = FakeWebSocket.CONNECTING;
	sent = [];

	constructor(url) {
		super();
		this.url = url;
		FakeWebSocket.last = this;
		FakeWebSocket.count++;
	}

	send(text) {
		this.sent.push(JSON.parse(text));
	}

	close() {
		this.readyState = FakeWebSocket.CLOSED;
	}

	/** The application accepts the connection. */
	accept() {
		this.readyState = FakeWebSocket.OPEN;
		this.dispatchEvent(new Event('open'));
	}

	/** The application sends a message. */
	receive(message) {
		this.dispatchEvent(new MessageEvent('message', { data: JSON.stringify(message) }));
	}

	/** The browser reports the end of the connection. */
	end() {
		this.readyState = FakeWebSocket.CLOSED;
		this.dispatchEvent(new Event('close'));
	}
}

/**
 * Gives the panel the parts of a browser that it needs.
 */
export function installBrowser() {
	globalThis.WebSocket = FakeWebSocket;
	globalThis.location = { protocol: 'http:', host: 'localhost' };
	FakeWebSocket.count = 0;
}
