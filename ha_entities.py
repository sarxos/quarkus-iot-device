class Entity:
    def __init__(self, entity_id, name, device_info):
        self.entity_id = entity_id
        self.name = name
        self._device_info = device_info
        self._state = None
        self.on_command = None  # callback(entity, value) - called when HA sends a command

    def _base_payload(self, device_id):
        return {
            "name": self.name,
            "unique_id": "{}_{}".format(device_id, self.entity_id),
            "device": self._device_info,
        }

    def get_state(self):
        return self._state

    def set_state(self, value):
        self._state = value


class SensorEntity(Entity):
    """Read-only sensor (e.g. liquid level measurement)."""

    def __init__(self, entity_id, name, device_info, unit=None, device_class=None):
        super().__init__(entity_id, name, device_info)
        self._unit = unit
        self._device_class = device_class
        self._state = 0

    @property
    def component(self):
        return "sensor"

    def get_discovery_payload(self, base_topic):
        device_id = self._device_info["identifiers"][0]
        payload = self._base_payload(device_id)
        payload["state_topic"] = "{}/{}/state".format(base_topic, self.entity_id)
        if self._unit:
            payload["unit_of_measurement"] = self._unit
        if self._device_class:
            payload["device_class"] = self._device_class
        return payload

    def get_state_topic(self, base_topic):
        return "{}/{}/state".format(base_topic, self.entity_id)

    def get_cmd_topic(self, base_topic):
        return None


class SwitchEntity(Entity):
    """Binary switch with ON/OFF state and HA command support."""

    def __init__(self, entity_id, name, device_info):
        super().__init__(entity_id, name, device_info)
        self._state = False

    @property
    def component(self):
        return "switch"

    def get_discovery_payload(self, base_topic):
        device_id = self._device_info["identifiers"][0]
        payload = self._base_payload(device_id)
        payload["state_topic"] = "{}/{}/state".format(base_topic, self.entity_id)
        payload["command_topic"] = "{}/{}/set".format(base_topic, self.entity_id)
        payload["payload_on"] = "ON"
        payload["payload_off"] = "OFF"
        return payload

    def get_state_topic(self, base_topic):
        return "{}/{}/state".format(base_topic, self.entity_id)

    def get_cmd_topic(self, base_topic):
        return "{}/{}/set".format(base_topic, self.entity_id)

    def get_state(self):
        return "ON" if self._state else "OFF"

    def set_state(self, value):
        if isinstance(value, bool):
            self._state = value
        elif isinstance(value, str):
            self._state = value.upper() == "ON"
        else:
            self._state = bool(value)

    @property
    def is_on(self):
        return self._state


class NumberEntity(Entity):
    """Numeric parameter settable from HA (e.g. thresholds, timers)."""

    def __init__(self, entity_id, name, device_info, min_val, max_val, step=1, unit=None):
        super().__init__(entity_id, name, device_info)
        self._min = min_val
        self._max = max_val
        self._step = step
        self._unit = unit
        self._state = min_val

    @property
    def component(self):
        return "number"

    def get_discovery_payload(self, base_topic):
        device_id = self._device_info["identifiers"][0]
        payload = self._base_payload(device_id)
        payload["state_topic"] = "{}/{}/state".format(base_topic, self.entity_id)
        payload["command_topic"] = "{}/{}/set".format(base_topic, self.entity_id)
        payload["min"] = self._min
        payload["max"] = self._max
        payload["step"] = self._step
        payload["mode"] = "box"
        if self._unit:
            payload["unit_of_measurement"] = self._unit
        return payload

    def get_state_topic(self, base_topic):
        return "{}/{}/state".format(base_topic, self.entity_id)

    def get_cmd_topic(self, base_topic):
        return "{}/{}/set".format(base_topic, self.entity_id)

    def get_state(self):
        return str(self._state)

    def set_state(self, value):
        try:
            v = float(value)
            self._state = max(self._min, min(self._max, v))
        except (ValueError, TypeError):
            pass

    @property
    def value(self):
        return self._state
