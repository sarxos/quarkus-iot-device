import assert from 'node:assert/strict';
import { beforeEach, mock, test } from 'node:test';

import { DeviceConnection } from '../ha-panel/connection.js';
import { FakeWebSocket, installBrowser } from './fakes.js';

let connection;
let states;

beforeEach(() => {

	installBrowser();

	mock.timers.reset();
	mock.timers.enable({ apis: ['setTimeout'] });

	connection = new DeviceConnection('/ws/device');
	states = [];

	connection.addEventListener('state', ({ detail }) => states.push(detail));
	connection.open();
});

test('sends a ping after a quiet time and stays open after the answer', () => {

	const ws = FakeWebSocket.last;

	ws.accept();
	mock.timers.tick(5000);

	assert.deepEqual(ws.sent, [{ type: 'ping' }]);

	ws.receive({ type: 'pong' });
	mock.timers.tick(4999);

	assert.deepEqual(states, ['connecting', 'open']);
});

test('connects again when nobody answers the ping', () => {

	FakeWebSocket.last.accept();

	mock.timers.tick(5000);
	mock.timers.tick(5000);

	assert.deepEqual(states, ['connecting', 'open', 'closed']);

	mock.timers.tick(1000);

	assert.equal(FakeWebSocket.count, 2);
	assert.equal(states.at(-1), 'connecting');
});

test('connects again when the connection does not open', () => {

	mock.timers.tick(5000);

	assert.deepEqual(states, ['connecting', 'closed']);
});

test('ignores the late end of a connection that it gave up', () => {

	const lost = FakeWebSocket.last;

	lost.accept();
	mock.timers.tick(5000);
	mock.timers.tick(5000);
	mock.timers.tick(1000);

	FakeWebSocket.last.accept();
	lost.end();

	assert.equal(states.at(-1), 'open');
	assert.equal(FakeWebSocket.count, 2);
});

test('waits longer after every failed connection, up to 10 seconds', () => {
	for (const wait of [1000, 2000, 4000, 8000, 10000, 10000]) {

		const before = FakeWebSocket.count;

		FakeWebSocket.last.end();

		mock.timers.tick(wait - 1);
		assert.equal(FakeWebSocket.count, before);

		mock.timers.tick(1);
		assert.equal(FakeWebSocket.count, before + 1);
	}
});

test('does not send a command without a connection', () => {

	assert.equal(connection.command('barrel', 'pump', 'ON'), false);

	FakeWebSocket.last.accept();

	assert.equal(connection.command('barrel', 'pump', 'ON'), true);
	assert.deepEqual(FakeWebSocket.last.sent, [{ device: 'barrel', entity: 'pump', value: 'ON' }]);
});
