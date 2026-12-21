// The component is a plain script, not a module, so it is a global object.

const { AsyncApiStandalone } = window;

// The document is one level above this page, also when the application has its own root path.

const url = new URL('../asyncapi.json', window.location.href).href;

// The list on the side has one group for each device and shows topics, not identifiers. Examples of
// code are off, because the component has none for MQTT.

const config = {
	show: {
		sidebar: true,
		operationExamples: false
	},
	sidebar: {
		showOperations: 'byOperationsTags',
		useChannelAddressAsIdentifier: true
	}
};

const container = document.getElementById('asyncapi');

AsyncApiStandalone.render({ schema: { url }, config }, container);
