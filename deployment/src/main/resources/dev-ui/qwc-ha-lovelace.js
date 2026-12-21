import { QwcHotReloadElement, html, css } from 'qwc-hot-reload-element';
import { JsonRpc } from 'jsonrpc';
import { notifier } from 'notifier';
import '@vaadin/button';
import '@vaadin/icon';
import 'qui-themed-code-block';

/**
 * Shows a Home Assistant dashboard card (Lovelace) for every device of the application. The user
 * copies the YAML and pastes it into the card editor of a dashboard. The server makes the cards
 * from the model, so a card has every entity of its device. After a live reload the page loads the
 * cards again, because the model can be different.
 *
 * @author Bartosz Firyn (sarxos)
 */
export class QwcHaLovelace extends QwcHotReloadElement {

	jsonRpc = new JsonRpc(this);

	/**
	 * Number of loads so far. The answer to an older load is ignored.
	 */
	_loads = 0;

	static styles = css`
		:host {
			display: flex;
			flex-direction: column;
			gap: 20px;
			padding: 10px 20px;
		}
		.hint {
			margin: 0;
			color: var(--lumo-secondary-text-color);
			font-size: var(--lumo-font-size-s);
		}
		.card {
			border: 1px solid var(--lumo-contrast-10pct);
			border-radius: var(--lumo-border-radius-l);
			overflow: hidden;
		}
		.header {
			display: flex;
			align-items: center;
			gap: 12px;
			padding: 8px 16px;
			background: var(--lumo-contrast-5pct);
			border-bottom: 1px solid var(--lumo-contrast-10pct);
		}
		.name {
			font-size: var(--lumo-font-size-l);
			font-weight: 600;
		}
		.device-id {
			font-size: var(--lumo-font-size-s);
			color: var(--lumo-success-text-color);
		}
		vaadin-button {
			margin-left: auto;
		}
	`;

	static properties = {
		_cards: { state: true },
		_error: { state: true }
	};

	connectedCallback() {
		super.connectedCallback();
		this._load();
	}

	/**
	 * Dev UI calls this after each new connection to the application, also after a live reload.
	 */
	hotReload() {
		this._load();
	}

	render() {

		if (this._error) {
			return html`<p class="hint">Cannot load the cards - ${this._error}</p>`;
		}
		if (!this._cards) {
			return html`<p class="hint">Loading the cards.</p>`;
		}
		if (this._cards.length === 0) {
			return html`<p class="hint">The application has no devices. Annotate a class with @HaDevice.</p>`;
		}

		return html`
			<p class="hint">
				Paste a card in the card editor of a Home Assistant dashboard. An entity that Home
				Assistant registered before it got the entity id from discovery keeps its old
				entity id, so a card can miss it.
			</p>
			${this._cards.map(card => this._renderCard(card))}
		`;
	}

	_renderCard({ device, yaml }) {
		return html`
			<div class="card">
				<div class="header">
					<span class="name">${device.name}</span>
					<code class="device-id">${device.id}</code>
					<vaadin-button theme="tertiary small" @click="${() => this._copy(device, yaml)}">
						<vaadin-icon icon="font-awesome-solid:copy" slot="prefix"></vaadin-icon>
						Copy
					</vaadin-button>
				</div>
				<qui-themed-code-block mode="yaml" .content="${yaml}"></qui-themed-code-block>
			</div>`;
	}

	/**
	 * Loads the devices, then the card of every device.
	 */
	async _load() {

		const load = ++this._loads;

		try {

			const { result: devices } = await this.jsonRpc.getDevices();

			const cards = await Promise.all(devices.map(async device => {

				const { result: yaml } = await this.jsonRpc.getLovelaceCard({ device: device.id });

				return { device, yaml };
			}));

			this._show(load, { cards });

		} catch (error) {
			this._show(load, { error: QwcHaLovelace._reason(error) });
		}
	}

	/**
	 * Shows the result of a load, the cards or an error, unless a newer load started.
	 */
	_show(load, { cards, error }) {
		if (load === this._loads) {
			this._cards = cards;
			this._error = error;
		}
	}

	/**
	 * Copies the card. The browser gives the clipboard only to a secure page, for example on
	 * localhost. Without it the user can still select the text of the card.
	 */
	async _copy(device, yaml) {
		try {
			await navigator.clipboard.writeText(yaml);
			notifier.showSuccessMessage(`Card of ${device.name} copied`);
		} catch {
			notifier.showWarningMessage('The browser does not allow copying. Select the text of the card and copy it.');
		}
	}

	/**
	 * Gives the text of a failed call. The JSON-RPC client of Dev UI rejects with the whole
	 * response, so the text is in the error member of the response.
	 */
	static _reason(error) {
		return error?.error?.message ?? error?.message ?? error;
	}
}

customElements.define('qwc-ha-lovelace', QwcHaLovelace);
