import assert from 'node:assert/strict';
import { beforeEach, mock, test } from 'node:test';

import { createApp } from 'vue';

import { NumberControl } from '../ha-panel/components/NumberControl.js';
import { SwitchControl } from '../ha-panel/components/SwitchControl.js';
import { SEND_COMMAND, useDevices } from '../ha-panel/devices.js';
import { dismiss, toasts } from '../ha-panel/toasts.js';

/**
 * Connection that keeps the commands. A test sends the answers of the application with emit.
 */
class FakeConnection extends EventTarget {

	isOpen = true;
	commands = [];

	command(device, entity, value) {

		if (this.isOpen) {
			this.commands.push(value);
		}

		return this.isOpen;
	}

	emit(type, detail) {
		this.dispatchEvent(new CustomEvent(type, { detail }));
	}
}

let connection;
let panel;

beforeEach(() => {

	// The messages go away before the timers of the last test do, because dismiss clears a timer.

	[...toasts].forEach(({ id }) => dismiss(id));

	mock.timers.reset();
	mock.timers.enable({ apis: ['setTimeout'] });

	connection = new FakeConnection();
	panel = useDevices(connection);

	connection.emit('snapshot', {
		mqtt_connected: false,
		devices: [{
			id: 'barrel',
			entities: [
				{ id: 'pump', name: 'Pump', kind: 'switch', value: false },
				{ id: 'level', name: 'Level', kind: 'number', value: 20 }
			]
		}]
	});
});

test('a second quick click asks for the opposite value', () => {

	const pump = control(SwitchControl, 'pump');

	click(pump);
	click(pump);

	assert.deepEqual(connection.commands, ['ON', 'OFF']);

	answer('accepted', 'pump', true);
	assert.equal(pump.isOn.value, false);

	answer('accepted', 'pump', false);
	assert.equal(pump.isOn.value, false);
	assert.equal(entity('pump').requested, undefined);
});

test('the next step of a number starts from the last step', () => {

	const level = control(NumberControl, 'level');

	level.onChange({ target: { value: '21' } });
	assert.equal(level.text.value, '21');

	level.onChange({ target: { value: '22' } });
	answer('accepted', 'level', 21);
	assert.equal(level.text.value, '22');

	answer('accepted', 'level', 22);
	assert.equal(level.text.value, 22);
});

test('a late answer keeps the text that the user types', () => {

	const level = control(NumberControl, 'level');

	level.onChange({ target: { value: '500' } });
	level.onInput({ target: { value: '9' } });
	answer('rejected', 'level', 20, 'outside range');

	assert.equal(level.text.value, '9');
	assert.deepEqual(texts(), ['Level - outside range']);
});

test('a rejected command brings back the value of the application', () => {

	const pump = control(SwitchControl, 'pump');

	click(pump);
	assert.equal(pump.isOn.value, true);

	answer('rejected', 'pump', false, 'the barrel is empty');
	assert.equal(pump.isOn.value, false);
});

test('a lost connection drops the commands without an answer', () => {

	const pump = control(SwitchControl, 'pump');

	click(pump);
	connection.emit('state', 'closed');

	assert.equal(pump.isOn.value, false);
	assert.deepEqual(texts(), ['Pump - connection lost, the command may have no effect']);
});

test('a click without a connection leaves the checkbox at the value of the application', () => {

	connection.isOpen = false;

	const target = click(control(SwitchControl, 'pump'));

	assert.equal(target.checked, false);
	assert.deepEqual(texts(), ['Pump - not connected, command not sent']);
});

test('the state of the broker comes from the application', () => {

	assert.equal(panel.mqttState.value, 'disconnected');

	connection.emit('mqtt', { connected: true });
	assert.equal(panel.mqttState.value, 'connected');

	connection.emit('state', 'closed');
	assert.equal(panel.mqttState.value, 'unknown');

	connection.emit('snapshot', { mqtt_connected: true, devices: [] });
	assert.equal(panel.mqttState.value, 'connected');

	connection.emit('mqtt', { connected: false });
	assert.equal(panel.mqttState.value, 'disconnected');
});

test('the same message shows once and stays longer', () => {

	const level = control(NumberControl, 'level');

	connection.isOpen = false;

	level.onChange({ target: { value: '21' } });
	mock.timers.tick(5000);

	level.onChange({ target: { value: '22' } });
	assert.equal(toasts.length, 1);

	mock.timers.tick(5000);
	assert.equal(toasts.length, 1);

	mock.timers.tick(1000);
	assert.equal(toasts.length, 0);
});

test('a change of the override shows also when the value is the same', () => {

	connection.emit('changed', { device: 'barrel', entity: 'level', value: 20, overridden: true, source: 'mqtt' });

	assert.equal(entity('level').overridden, true);
});

/**
 * Returns what a control gives to its template. The controls get the function that sends a
 * command from the application, so the setup runs inside one.
 */
function control(component, id) {

	const app = createApp({});

	app.provide(SEND_COMMAND, panel.sendCommand);

	return app.runWithContext(() => component.setup({
		device: panel.devices.value[0],
		entity: entity(id)
	}));
}

function entity(id) {
	return panel.devices.value[0].entities.find(entity => entity.id === id);
}

/** Clicks a checkbox. The browser changes it before the control gets the event. */
function click(checkbox) {

	const target = { checked: !checkbox.isOn.value };

	checkbox.onChange({ target });

	return target;
}

function answer(type, id, value, reason) {
	connection.emit(type, { device: 'barrel', entity: id, value, reason });
}

function texts() {
	return toasts.map(({ text }) => text);
}
