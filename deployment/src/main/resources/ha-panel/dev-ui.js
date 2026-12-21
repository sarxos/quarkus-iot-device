/*
 * Everything the panel knows about the Quarkus Dev UI. In dev mode the Dev UI shows the panel
 * inside its own page, on the same address, so the panel can take its theme and use its IDE
 * support. Outside the Dev UI these functions do nothing.
 */
import { meta } from './meta.js';
import { showError } from './toasts.js';

/** Path of the Dev UI, empty outside dev mode. */
const devUiPath = meta('ha-dev-ui-path');

/** Identifier of the only JSON-RPC request on a connection. */
const REQUEST_ID = 1;

/** Tells whether the Dev UI shows the panel now. */
export const isInDevUi = devUiPath !== '' && window.parent !== window;

/**
 * Copies the colours of the Dev UI theme into the panel, now and after every change of the theme.
 * The Dev UI keeps them as CSS variables in the style of its body.
 */
export function followDevUiTheme() {

	if (!isInDevUi) {
		return;
	}

	const source = window.parent.document.body;
	const observer = new MutationObserver(() => copyVariables(source.style));

	copyVariables(source.style);

	observer.observe(source, { attributeFilter: ['style'] });
}

function copyVariables(style) {
	for (const name of style) {
		if (name.startsWith('--')) {
			document.documentElement.style.setProperty(name, style.getPropertyValue(name));
		}
	}
}

/**
 * Opens a class in the IDE, like the links of the Dev UI do. It calls a JSON-RPC method that the
 * Dev UI keeps for its own pages, so a new Quarkus version can change it.
 *
 * @param {string} className the full name of the class
 */
export function openInIde(className) {

	const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
	const ws = new WebSocket(`${protocol}//${location.host}${devUiPath}/json-rpc-ws`);
	const request = {
		jsonrpc: '2.0',
		id: REQUEST_ID,
		method: 'devui-ide-interaction_open',
		params: { fileName: className, lang: 'java', lineNumber: '0' }
	};

	ws.addEventListener('open', () => ws.send(JSON.stringify(request)));
	ws.addEventListener('error', () => showError('Cannot connect to the Dev UI to open the class'));
	ws.addEventListener('message', event => {

		const response = JSON.parse(event.data);

		if (response.id !== REQUEST_ID) {
			return;
		}
		if (response.error) {
			showError(`Cannot open the class - ${response.error.message}`);
		}

		ws.close();
	});
}
