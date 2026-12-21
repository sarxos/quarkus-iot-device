import { reactive, toRefs } from 'vue';

import { showError, showInfo } from './toasts.js';

/**
 * Key of the function that sends a command. A component gets the function with inject, so the
 * components between do not pass it on.
 */
export const SEND_COMMAND = Symbol('sendCommand');

/**
 * States of the connection between the application and the MQTT broker. It is unknown while the
 * panel has no connection to the application.
 */
const MqttState = Object.freeze({
	UNKNOWN: 'unknown',
	CONNECTED: 'connected',
	DISCONNECTED: 'disconnected'
});

/**
 * Keeps the devices up to date with the events of the connection.
 *
 * An entity with a command on its way has two more fields. The field requested is the last value
 * that the user asked for, in wire format, and unanswered is the number of commands without a
 * final answer. The controls show the requested value, so the next click or step starts from it
 * also when the application answers slowly.
 *
 * @param {DeviceConnection} connection the connection to the application
 * @returns the devices, the state of the connection, the state of the connection between the
 * application and the MQTT broker, and the function that sends a command
 */
export function useDevices(connection) {

	const state = reactive({
		devices: [],
		isLoaded: false,
		connectionState: 'connecting',
		mqttState: MqttState.UNKNOWN
	});

	connection.addEventListener('state', ({ detail }) => {

		state.connectionState = detail;

		if (detail === 'closed') {

			// Only the application knows about the broker, and nobody can ask it now.

			state.mqttState = MqttState.UNKNOWN;
			dropCommands();
		}
	});

	connection.addEventListener('snapshot', ({ detail }) => {
		state.devices = detail.devices;
		state.mqttState = mqttStateOf(detail.mqtt_connected);
		state.isLoaded = true;
	});

	connection.addEventListener('mqtt', ({ detail }) => {
		state.mqttState = mqttStateOf(detail.connected);
	});

	connection.addEventListener('changed', ({ detail }) => {

		const { device, entity } = find(detail);

		// The device can be gone from the panel, when the application restarted without it.

		if (!entity) {
			return;
		}

		entity.value = detail.value;
		entity.overridden = detail.overridden;
		entity.source = detail.source;
		device.changedAt = performance.now();
	});

	connection.addEventListener('accepted', ({ detail }) => {

		const { entity } = find(detail);

		if (entity) {
			settle(entity, detail.value);
		}
	});

	connection.addEventListener('rejected', ({ detail }) => {

		const { entity } = find(detail);

		if (entity) {
			settle(entity, detail.value);
			showError(`${entity.name} - ${detail.reason}`);
		}
	});

	connection.addEventListener('queued', ({ detail }) => {

		const { entity } = find(detail);

		if (entity) {
			showInfo(`${entity.name} - the command waits until the device is ready`);
		}
	});

	/**
	 * Finds the device and the entity that a message is about.
	 */
	function find(message) {

		const device = state.devices.find(({ id }) => id === message.device);
		const entity = device?.entities.find(({ id }) => id === message.entity);

		return { device, entity };
	}

	/**
	 * Takes the final answer to one command. The requested value goes away with the last answer,
	 * because until then a newer command is on its way. An answer to a command that waited goes to
	 * all browsers, so it can also come to a panel that sent nothing.
	 */
	function settle(entity, value) {

		entity.value = value;

		if (entity.unanswered > 1) {
			entity.unanswered--;
		} else {
			forgetCommands(entity);
		}
	}

	function forgetCommands(entity) {
		entity.unanswered = 0;
		entity.requested = undefined;
	}

	/**
	 * Tells the user about the commands that got no answer before the connection closed. Nobody
	 * knows whether they took effect. The next snapshot has the current values.
	 */
	function dropCommands() {
		state.devices
			.flatMap(({ entities }) => entities)
			.filter(({ unanswered }) => unanswered > 0)
			.forEach(entity => {
				forgetCommands(entity);
				showError(`${entity.name} - connection lost, the command may have no effect`);
			});
	}

	function sendCommand(device, entity, value) {

		const isSent = connection.command(device.id, entity.id, value);

		if (!isSent) {
			showError(`${entity.name} - not connected, command not sent`);
			return;
		}

		entity.requested = value;
		entity.unanswered = (entity.unanswered ?? 0) + 1;
	}

	return { ...toRefs(state), sendCommand };
}

function mqttStateOf(isConnected) {
	return isConnected ? MqttState.CONNECTED : MqttState.DISCONNECTED;
}
