import { createApp } from 'vue';

import { App } from './components/App.js';
import { DeviceConnection } from './connection.js';
import { followDevUiTheme } from './dev-ui.js';
import { meta } from './meta.js';

const connection = new DeviceConnection(meta('ha-ws-path'));

followDevUiTheme();

createApp(App, { connection }).mount('#app');

connection.open();
