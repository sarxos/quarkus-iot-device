import { LitElement, html, css } from 'lit';
import { live } from 'lit/directives/live.js';
import { JsonRpc } from 'jsonrpc';
import { connectionState } from 'connection-state';
import { notifier } from 'notifier';
import { columnBodyRenderer } from '@vaadin/grid/lit.js';
import '@vaadin/grid';
import '@vaadin/button';
import '@vaadin/icon';
import '@vaadin/checkbox';
import '@vaadin/number-field';
import 'qui-badge';
import 'qui-ide-link';

/**
 * Lists devices of the application and their entities with current values. Loads the devices once,
 * then applies changes from the stream, so the values are live.
 *
 * Writable entities have controls - a checkbox for a switch, a number field for a number. A change
 * goes to the registry as a command, with the same validation as a command from Home Assistant.
 *
 * @author Bartosz Firyn (sarxos)
 */
export class QwcHaDevices extends LitElement {

	jsonRpc = new JsonRpc(this);

	/**
	 * Time in milliseconds that the icon stays lit after the last change of the device. It is
	 * longer than the usual time between changes, so a busy device stays lit and does not blink.
	 */
	static FLASH_HOLD = 1500;

	/**
	 * Time in milliseconds between two rings of a device that stays lit. Without it, a busy device
	 * shows the ring only once.
	 */
	static RING_PERIOD = 10000;

	/**
	 * Timers that switch the icons off, by device identifier.
	 */
	_flashes = new Map();

	/**
	 * Times of the last ring, by device identifier.
	 */
	_rings = new Map();

	/**
	 * Number of device loads so far. A response to an older load is ignored.
	 */
	_loads = 0;

	static styles = css`
		:host {
			display: flex;
			flex-direction: column;
			gap: 20px;
			padding: 10px 20px;
		}
		.device {
			display: flex;
			flex-direction: column;
			border: 1px solid var(--lumo-contrast-10pct);
			border-radius: var(--lumo-border-radius-l);
			overflow: hidden;
		}
		.header {
			display: flex;
			flex-wrap: wrap;
			align-items: center;
			gap: 6px 12px;
			padding: 8px 16px;
			background: var(--lumo-contrast-5pct);
			border-bottom: 1px solid var(--lumo-contrast-10pct);
		}
		.icon-box {
			position: relative;
			flex: none;
			display: flex;
		}
		.icon {
			width: 28px;
			height: 28px;
			padding: 6px;
			box-sizing: border-box;
			border-radius: var(--lumo-border-radius-m);
			color: var(--lumo-success-text-color);
			background: var(--lumo-success-color-10pct);
			transition: color 600ms ease-out, filter 600ms ease-out;
		}
		.icon-box.active .icon {
			color: var(--lumo-body-text-color);
			filter: drop-shadow(0 0 3px var(--lumo-success-color));
			transition-duration: 150ms;
		}
		.ring {
			position: absolute;
			inset: 0;
			border: 2px solid var(--lumo-success-color);
			border-radius: var(--lumo-border-radius-m);
			opacity: 0;
			pointer-events: none;
		}
		@media (prefers-reduced-motion: reduce) {
			.icon {
				transition: none;
			}
		}
		.name {
			font-size: var(--lumo-font-size-l);
			font-weight: 600;
		}
		.device-id {
			font-size: var(--lumo-font-size-s);
			color: var(--lumo-success-text-color);
			opacity: 0.8;
		}
		.bean-class {
			color: var(--lumo-contrast-50pct);
		}
		.tag {
			display: inline-flex;
			border: 1px solid var(--lumo-contrast-20pct);
			border-radius: var(--lumo-border-radius-s);
			font-size: var(--lumo-font-size-xs);
			line-height: 1.6;
			overflow: hidden;
		}
		.tag-label {
			padding: 0 6px;
			color: var(--lumo-contrast-50pct);
			background: var(--lumo-contrast-5pct);
			border-right: 1px solid var(--lumo-contrast-20pct);
		}
		.tag-value {
			padding: 0 6px;
			color: var(--lumo-contrast-80pct);
		}
		.meta {
			display: flex;
			align-items: center;
			gap: 10px;
			margin-left: auto;
			font-size: var(--lumo-font-size-s);
			color: var(--lumo-contrast-50pct);
			white-space: nowrap;
		}
		.separator {
			width: 1px;
			height: 14px;
			background: var(--lumo-contrast-20pct);
		}
		.dim {
			color: var(--lumo-contrast-50pct);
		}
		.cell {
			display: flex;
			align-items: center;
			gap: 6px;
			height: var(--lumo-size-s);
		}
		.card-yaml {
			display: flex;
			flex-direction: column;
			gap: 6px;
			padding: 8px 16px;
			border-bottom: 1px solid var(--lumo-contrast-10pct);
		}
		.card-yaml vaadin-button {
			align-self: flex-start;
		}
		.card-yaml textarea {
			font-family: var(--lumo-font-family-monospace, monospace);
			font-size: var(--lumo-font-size-s);
			color: var(--lumo-body-text-color);
			background: var(--lumo-contrast-5pct);
			border: 1px solid var(--lumo-contrast-20pct);
			border-radius: var(--lumo-border-radius-m);
			resize: vertical;
		}
		vaadin-number-field {
			padding-top: 0;
			padding-bottom: 0;
		}
	`;

	static properties = {
		_devices: { state: true },
		_card: { state: true }
	};

	connectedCallback() {
		super.connectedCallback();
		this._wasConnected = true;
		this._onConnection = () => this._reloadWhenConnected();
		connectionState.addObserver(this._onConnection, ['current']);
		this._load();
	}

	disconnectedCallback() {
		super.disconnectedCallback();
		connectionState.removeObserver(this._onConnection);
		this._stream?.cancel();
		this._flashes.forEach(timer => clearTimeout(timer));
		this._flashes.clear();
		this._rings.clear();
	}

	render() {

		if (!this._devices) {
			return html`<span class="dim">Loading devices...</span>`;
		}
		if (this._devices.length === 0) {
			return html`<span class="dim">No devices. Annotate class with @HaDevice.</span>`;
		}

		return html`${this._devices.map(device => this._renderDevice(device))}`;
	}

	_renderDevice(device) {
		return html`
			<div class="device">
				<div class="header">
					<span class="icon-box" data-device="${device.id}">
						<vaadin-icon class="icon" icon="font-awesome-solid:microchip"></vaadin-icon>
						<span class="ring"></span>
					</span>
					<span class="name">${device.name}</span>
					<code class="device-id">${device.id}</code>
					${QwcHaDevices._tag('Manufacturer', device.manufacturer)}
					${QwcHaDevices._tag('Model', device.model)}
					<div class="meta">
						<qui-ide-link fileName="${device.beanClass}"><code class="bean-class">${device.beanClass}</code></qui-ide-link>
						<span class="separator"></span>
						<span>${QwcHaDevices._count(device.entities.length)}</span>
						<span class="separator"></span>
						<vaadin-button
							theme="tertiary small"
							title="Copies a Home Assistant dashboard card with the entities of this device. Paste it in the card editor of a dashboard. An entity that Home Assistant registered before it got the entity id from discovery keeps its old entity id, so the card can miss it."
							@click="${() => this._copyCard(device)}">
							<vaadin-icon icon="font-awesome-solid:copy" slot="prefix"></vaadin-icon>
							Copy card
						</vaadin-button>
					</div>
				</div>
				${this._renderCard(device)}
				<vaadin-grid .items="${device.entities}" theme="row-stripes no-border" all-rows-visible>
					<vaadin-grid-column header="Entity" flex-grow="2" ${columnBodyRenderer(this._renderEntity, [])}></vaadin-grid-column>
					<vaadin-grid-column header="Kind" width="220px" flex-grow="0" ${columnBodyRenderer(this._renderKind, [])}></vaadin-grid-column>
					<vaadin-grid-column header="Value" width="260px" flex-grow="0" ${columnBodyRenderer(entity => this._renderValue(device, entity), [])}></vaadin-grid-column>
					<vaadin-grid-column header="Details" flex-grow="2" ${columnBodyRenderer(this._renderDetails, [])}></vaadin-grid-column>
					<vaadin-grid-column header="Last change by" width="150px" flex-grow="0" ${columnBodyRenderer(this._renderSource, [])}></vaadin-grid-column>
				</vaadin-grid>
			</div>`;
	}

	/**
	 * Shows the card of the device when the browser does not let the page write to the clipboard,
	 * for example when Dev UI is opened over plain HTTP from another machine. The text is selected,
	 * so the user copies it with one shortcut.
	 */
	_renderCard(device) {

		if (this._card?.device !== device.id) {
			return '';
		}

		// The card ends with a new line, which would add one empty row.

		const lines = this._card.yaml
			.trimEnd()
			.split('\n')
			.length;

		return html`
			<div class="card-yaml">
				<span class="dim">The browser does not allow copying. Copy the card from here and paste it in a dashboard of Home Assistant.</span>
				<textarea readonly rows="${lines}" .value="${this._card.yaml}" @focus="${event => event.target.select()}"></textarea>
				<vaadin-button theme="tertiary small" @click="${() => { this._card = null; }}">Close</vaadin-button>
			</div>`;
	}

	_renderEntity(entity) {
		return html`
			<div class="cell">
				<span>${entity.name}</span>
				<code class="dim">${entity.id}</code>
			</div>`;
	}

	_renderKind(entity) {

		const access = entity.writable ? 'writable' : 'read only';

		return html`
			<div class="cell">
				<qui-badge small>${entity.kind}</qui-badge>
				<span class="dim">${access}</span>
			</div>`;
	}

	_renderValue(device, entity) {

		const badge = entity.overridden ? html`<qui-badge level="warning" small>overridden</qui-badge>` : '';

		if (entity.writable && entity.kind === 'switch') {
			return html`
				<div class="cell">
					<vaadin-checkbox
						label="${QwcHaDevices._format(entity.value === true)}"
						.checked="${live(entity.value === true)}"
						@change="${event => this._send(device, entity, event.target.checked ? 'ON' : 'OFF')}">
					</vaadin-checkbox>
					${badge}
				</div>`;
		}
		if (entity.writable && entity.kind === 'number') {
			return html`
				<div class="cell">
					<vaadin-number-field
						theme="small"
						min="${entity.min}"
						max="${entity.max}"
						step="${entity.step}"
						step-buttons-visible
						.value="${live(String(entity.value ?? ''))}"
						@change="${event => this._send(device, entity, event.target.value)}">
						<span slot="suffix">${entity.unit ?? ''}</span>
					</vaadin-number-field>
					${badge}
				</div>`;
		}
		if (entity.value === undefined || entity.value === null) {
			return html`<div class="cell dim">no value yet</div>`;
		}

		const value = QwcHaDevices._format(entity.value);
		const unit = entity.unit ?? '';

		return html`
			<div class="cell">
				<span>${value} ${unit}</span>
				${badge}
			</div>`;
	}

	_renderDetails(entity) {

		const details = [];

		if (entity.deviceClass) {
			details.push(entity.deviceClass);
		}
		if (entity.stateClass) {
			details.push(entity.stateClass);
		}
		if (entity.min !== undefined && entity.max !== undefined) {
			details.push(`${entity.min} - ${entity.max}`);
		}
		if (entity.every) {
			details.push(`every ${entity.every}`);
		}
		if (entity.computed) {
			details.push('computed');
		}

		return html`<span class="dim">${details.join(', ')}</span>`;
	}

	_renderSource(entity) {
		return html`<span class="dim">${entity.source ?? ''}</span>`;
	}

	/**
	 * Copies the YAML of a Home Assistant dashboard card for the device to the clipboard. The
	 * server makes the card from the model, so the card has every entity of the device.
	 */
	_copyCard(device) {
		this.jsonRpc
			.getLovelaceCard({ device: device.id })
			.then(response => QwcHaDevices._writeToClipboard(response.result)
				.then(() => {
					this._card = null;
					notifier.showSuccessMessage(`Card of ${device.name} copied, paste it in a dashboard of Home Assistant`);
				})
				.catch(() => this._showCard(device, response.result)))
			.catch(error => notifier.showErrorMessage(`Cannot get the card: ${QwcHaDevices._reason(error)}`));
	}

	/**
	 * Writes text to the clipboard. Outside a secure context, for example over plain HTTP from
	 * another machine, the browser has no clipboard object at all. Then the returned promise is
	 * rejected, the same as when the browser refuses to write.
	 */
	static _writeToClipboard(text) {

		if (!navigator.clipboard) {
			return Promise.reject(new Error('The browser has no clipboard in this context'));
		}

		return navigator.clipboard.writeText(text);
	}

	/**
	 * Gives the text of a failed call. The JSON-RPC client of Dev UI rejects with the whole
	 * response, so the text is in the error member of the response.
	 */
	static _reason(error) {
		return error?.error?.message ?? error?.message ?? error;
	}

	/**
	 * Shows the card text under the device header and selects it, when the clipboard is not
	 * available.
	 */
	_showCard(device, yaml) {
		this._card = { device: device.id, yaml: yaml };
		this.updateComplete.then(() => this.renderRoot
			.querySelector('.card-yaml textarea')
			?.focus());
	}

	/**
	 * Sends a command. An accepted command comes back as a change in the stream. A queued one
	 * waits until the device is ready, for example until its values are restored after a
	 * restart. The control shows the current value again, because the command can still be
	 * rejected, and then no change comes. When the command takes effect, it comes back as a
	 * change. A rejected one shows the reason and puts the current value back into the control.
	 */
	_send(device, entity, value) {
		this.jsonRpc
			.command({ device: device.id, entity: entity.id, value: value })
			.then(response => {

				if (response.result.queued) {
					notifier.showInfoMessage('The command waits until the device is ready');
					this._update(device.id, entity.id, current => ({ ...current }));
					return;
				}

				if (response.result.accepted) {
					return;
				}

				notifier.showErrorMessage(response.result.reason);
				this._update(device.id, entity.id, current => ({ ...current }));
			});
	}

	/**
	 * Puts a change from the stream into the list.
	 */
	/**
	 * Loads the devices, then subscribes to the changes. A new load cancels the old subscription.
	 * A response to an old load is ignored, so it cannot replace a newer one.
	 */
	_load() {

		const load = ++this._loads;

		this._stream?.cancel();
		this._stream = null;

		this.jsonRpc
			.getDevices()
			.then(response => {

				if (load !== this._loads) {
					return;
				}

				this._devices = response.result;
				this._stream = this.jsonRpc
					.streamChanges()
					.onNext(response => this._apply(response.result));
			});
	}

	/**
	 * Loads the devices again when the Dev UI connects again. This occurs after the application
	 * restarts or reloads in dev mode. The old subscription stops on the server, and the values
	 * on the page can be old.
	 */
	_reloadWhenConnected() {

		const connected = connectionState.current.isConnected;
		const reconnected = connected && !this._wasConnected;

		this._wasConnected = connected;

		if (reconnected) {
			this._load();
		}
	}

	_apply(change) {
		this._update(change.device, change.entity, entity => ({
			...entity,
			value: change.value,
			overridden: change.overridden,
			source: change.source
		}));
		this._flash(change.device);
	}

	/**
	 * Lights the icon of the device after a change. The first change also sends a ring out from
	 * the icon. Later changes only keep the icon lit, so a busy device does not blink. A device that
	 * stays lit sends a ring again after each {@link RING_PERIOD}. When the user asks for less
	 * motion, the ring does not show.
	 */
	_flash(deviceId) {

		const box = this.renderRoot.querySelector(`.icon-box[data-device="${CSS.escape(deviceId)}"]`);

		if (!box) {
			return;
		}

		const now = performance.now();
		const lit = this._flashes.has(deviceId);
		const due = !lit || now - this._rings.get(deviceId) >= QwcHaDevices.RING_PERIOD;
		const calm = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

		if (due && !calm) {
			this._rings.set(deviceId, now);
			box
				.querySelector('.ring')
				.animate([
					{ opacity: 0.8, transform: 'scale(1)' },
					{ opacity: 0, transform: 'scale(1.8)' }
				], {
					duration: 800,
					easing: 'ease-out'
				});
		}

		box.classList.add('active');

		clearTimeout(this._flashes.get(deviceId));

		this._flashes.set(deviceId, setTimeout(() => {
			box.classList.remove('active');
			this._flashes.delete(deviceId);
			this._rings.delete(deviceId);
		}, QwcHaDevices.FLASH_HOLD));
	}

	/**
	 * Replaces one entity with the result of the function. Creates new objects, so Lit and the grid
	 * render the entity again.
	 */
	_update(deviceId, entityId, update) {
		this._devices = this._devices.map(device => {

			if (device.id !== deviceId) {
				return device;
			}

			const entities = device.entities.map(entity => {

				if (entity.id !== entityId) {
					return entity;
				}

				return update(entity);
			});

			return { ...device, entities };
		});
	}

	/**
	 * Returns a tag with two parts - a label and a value, for example Model | EX-004-LG. The label
	 * shows where the value starts and ends. Returns nothing when the value is empty.
	 */
	static _tag(label, value) {

		if (!value) {
			return '';
		}

		return html`
			<span class="tag">
				<span class="tag-label">${label}</span>
				<span class="tag-value">${value}</span>
			</span>`;
	}

	/**
	 * Returns the number of entities as text, for example 1 entity or 3 entities.
	 */
	static _count(count) {

		const noun = count === 1 ? 'entity' : 'entities';

		return `${count} ${noun}`;
	}

	/**
	 * Formats a value like Home Assistant does on the wire - ON or OFF for booleans.
	 */
	static _format(value) {

		if (value === true) {
			return 'ON';
		}
		if (value === false) {
			return 'OFF';
		}

		return String(value);
	}
}

customElements.define('qwc-ha-devices', QwcHaDevices);

