/*
 * Service panel of the Home Assistant extension. It shows every device and entity that the
 * WebSocket endpoint sends, with live values. Writable switches and numbers get controls. A
 * command goes to the same endpoint, so the registry validates it like a command from Home
 * Assistant. The page knows nothing about a particular device - a new entity appears here without
 * a change in this file.
 *
 * Protocol of the endpoint (DeviceSocket and Messages in the extension):
 *   server to client  {"type":"snapshot","devices":[...]}
 *   server to client  {"type":"changed","device":..,"entity":..,"value":..,"overridden":..}
 *   server to client  {"type":"rejected","device":..,"entity":..,"reason":..,"value":..}
 *   client to server  {"device":..,"entity":..,"value":"ON"}
 */
(() => {
	'use strict';

	/** Shortest wait before a new connection, in milliseconds. */
	const MIN_RETRY = 1000;

	/** Longest wait before a new connection, in milliseconds. */
	const MAX_RETRY = 10000;

	/** Path of the WebSocket endpoint, written into the page by the build. */
	const socketPath = document
		.querySelector('meta[name="ha-socket-path"]')
		.getAttribute('content');

	/** Rows of the entity table, by device identifier and entity identifier. */
	const rows = new Map();

	let socket = null;
	let retry = MIN_RETRY;

	/**
	 * Opens the WebSocket connection. When the connection closes, it opens a new one after a wait
	 * that grows up to MAX_RETRY.
	 */
	function connect() {

		const protocol = location.protocol === 'https:' ? 'wss' : 'ws';

		socket = new WebSocket(`${protocol}://${location.host}${socketPath}`);
		socket.onopen = onOpen;
		socket.onmessage = onMessage;
		socket.onclose = onClose;

		showConnection('connecting');
	}

	function onOpen() {
		retry = MIN_RETRY;
		showConnection('open');
	}

	function onClose() {
		showConnection('closed');
		setTimeout(connect, retry);
		retry = Math.min(retry * 2, MAX_RETRY);
	}

	function onMessage(event) {

		const message = JSON.parse(event.data);

		switch (message.type) {
			case 'snapshot':
				renderDevices(message.devices);
				break;
			case 'changed':
				onChanged(message);
				break;
			case 'rejected':
				onRejected(message);
				break;
			default:
				console.warn('Unknown message from the Home Assistant extension', message);
		}
	}

	function onChanged(message) {

		const row = findRow(message.device, message.entity);

		// The endpoint sends changes of all devices, also before the snapshot arrives.
		if (!row) {
			return;
		}

		row.entity.value = message.value;
		row.entity.overridden = message.overridden;
		row.rejected.textContent = '';

		renderValue(row);
	}

	function onRejected(message) {

		const row = findRow(message.device, message.entity);

		if (!row) {
			return;
		}

		row.entity.value = message.value;
		row.rejected.textContent = `Rejected: ${message.reason}`;

		renderValue(row);
	}

	/**
	 * Finds the row of an entity. A command may name only the entity, so the device can be null.
	 */
	function findRow(deviceId, entityId) {

		if (deviceId) {
			return rows.get(deviceId)?.get(entityId);
		}

		for (const entities of rows.values()) {
			if (entities.has(entityId)) {
				return entities.get(entityId);
			}
		}

		return undefined;
	}

	function send(row, value) {

		// A socket that is not open loses the command (closed) or throws (connecting). So the
		// panel tells the user and puts the control back to the last known value.
		if (!socket || socket.readyState !== WebSocket.OPEN) {
			row.rejected.textContent = 'Not connected, command not sent';
			renderValue(row);
			return;
		}

		const command = {
			device: row.device.id,
			entity: row.entity.id,
			value: value
		};

		socket.send(JSON.stringify(command));
	}

	function showConnection(state) {

		const badge = document.getElementById('connection');

		badge.dataset.state = state;
		badge.textContent = state;
	}

	/**
	 * Draws all devices again from a snapshot. A snapshot comes after every new connection, so a
	 * number field that the user is typing into keeps its text and the focus.
	 */
	function renderDevices(devices) {

		const main = document.getElementById('devices');
		const typing = typingRow();

		rows.clear();
		main.replaceChildren(...devices.map(renderDevice));

		if (devices.length === 0) {
			main.append(element('p', 'dim', 'The application has no devices.'));
		}
		if (typing) {
			restoreTyping(typing);
		}
	}

	/**
	 * Finds the number field that has the focus, with its row and its text.
	 */
	function typingRow() {

		for (const entities of rows.values()) {
			for (const row of entities.values()) {

				const input = row.control.querySelector('input[type="number"]');

				if (input && input === document.activeElement) {
					return { device: row.device.id, entity: row.entity.id, text: input.value };
				}
			}
		}

		return null;
	}

	/**
	 * Puts the text and the focus back into the number field of the same entity after a redraw.
	 * The entity may be gone after a restart of the application.
	 */
	function restoreTyping(typing) {

		const row = findRow(typing.device, typing.entity);
		const input = row?.control.querySelector('input[type="number"]');

		if (!input) {
			return;
		}

		input.value = typing.text;
		input.focus();
	}

	function renderDevice(device) {

		const section = element('section', 'device');
		const details = element('div', 'details');

		details.append(
			element('span', 'dim', device.id),
			element('span', 'dim', device.manufacturer ?? ''),
			element('span', 'dim', device.model ?? ''));

		const table = element('table');
		const head = element('tr');

		for (const title of ['Entity', 'Kind', 'Value', 'Updates']) {
			head.append(element('th', null, title));
		}

		const body = element('tbody');
		const entities = new Map();

		for (const entity of device.entities) {

			const row = renderEntity(device, entity);

			entities.set(entity.id, row);
			body.append(row.tr);
		}

		rows.set(device.id, entities);
		table.append(element('thead'), body);
		table.tHead.append(head);
		section.append(element('h2', null, device.name), details, table);

		return section;
	}

	function renderEntity(device, entity) {

		const tr = element('tr');
		const name = element('td');
		const kind = element('td');
		const value = element('td');
		const updates = element('td', 'dim', updatesOf(entity));
		const rejected = element('div', 'rejected');
		const control = element('div', 'value');

		name.append(element('span', null, entity.name), element('span', 'id dim', entity.id));
		kind.append(element('span', 'badge', entity.kind), ' ', element('span', 'dim', entity.writable ? 'writable' : 'read only'));
		value.append(control, rejected);
		tr.append(name, kind, value, updates);

		const row = { device, entity, tr, control, rejected };

		renderValue(row);

		return row;
	}

	/**
	 * Draws the value cell of a row again, from row.entity. A number field that has the focus
	 * keeps its text, so a change from elsewhere does not overwrite what the user types.
	 */
	function renderValue(row) {

		const entity = row.entity;
		const focused = row.control.contains(document.activeElement);
		const typing = focused && entity.kind === 'number';

		if (typing) {
			return;
		}

		const parts = [];

		if (entity.writable && entity.kind === 'switch') {
			parts.push(switchControl(row));
		} else if (entity.writable && entity.kind === 'number') {
			parts.push(numberControl(row));
		} else if (entity.value === undefined || entity.value === null) {
			parts.push(element('span', 'dim', 'no value yet'));
		} else {
			parts.push(element('span', null, `${format(entity.value)} ${entity.unit ?? ''}`));
		}

		if (entity.overridden) {
			parts.push(element('span', 'badge warning', 'overridden'));
		}

		row.control.replaceChildren(...parts);
	}

	function switchControl(row) {

		const input = element('input');
		const value = row.entity.value;
		const unknown = value === undefined || value === null;
		const on = value === true;
		const text = unknown ? 'no value yet' : format(on);

		// A switch without a value is neither on nor off, so the checkbox is indeterminate and a
		// click turns it on.
		input.type = 'checkbox';
		input.role = 'switch';
		input.checked = on;
		input.indeterminate = unknown;
		input.title = text;
		input.addEventListener('change', () => send(row, input.checked ? 'ON' : 'OFF'));

		const label = element('label', 'value');

		label.append(input, element('span', unknown ? 'dim' : null, text));

		return label;
	}

	function numberControl(row) {

		const entity = row.entity;
		const input = element('input');
		const label = element('label', 'value');

		input.type = 'number';
		input.value = entity.value ?? '';
		input.min = entity.min ?? '';
		input.max = entity.max ?? '';
		input.step = entity.step ?? 'any';
		input.addEventListener('change', () => send(row, input.value));
		input.addEventListener('blur', () => renderValue(row));

		label.append(input, element('span', 'dim', entity.unit ?? ''));

		return label;
	}

	function updatesOf(entity) {

		if (entity.every) {
			return `every ${entity.every}`;
		}
		if (entity.computed) {
			return 'computed';
		}

		return '';
	}

	function format(value) {

		if (value === true) {
			return 'ON';
		}
		if (value === false) {
			return 'OFF';
		}

		return String(value);
	}

	/**
	 * Creates an element with an optional class and text. Text goes in as text, never as HTML.
	 */
	function element(tag, className, text) {

		const node = document.createElement(tag);

		if (className) {
			node.className = className;
		}
		if (text !== undefined) {
			node.textContent = text;
		}

		return node;
	}

	connect();
})();
