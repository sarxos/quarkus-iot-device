import json
from umqtt.robust import MQTTClient


class HADevice:
    """
    Home Assistant MQTT device abstraction.

    Registers entities via MQTT Discovery so HA automatically creates
    the device and its entities without any custom integration.

    Discovery prefix follows the HA convention:
        homeassistant/<component>/<device_id>/<entity_id>/config
    """

    DISCOVERY_PREFIX = "homeassistant"

    def __init__(self, device_id, device_name, mqtt_host, mqtt_port=1883,
                 mqtt_user=None, mqtt_password=None,
                 manufacturer="DIY", model="Custom Device"):
        self._device_id = device_id
        self._base_topic = device_id
        self._entities = {}
        self._cmd_topics = {}

        self._device_info = {
            "identifiers": [device_id],
            "name": device_name,
            "model": model,
            "manufacturer": manufacturer,
        }

        self._client = MQTTClient(
            client_id=device_id,
            server=mqtt_host,
            port=mqtt_port,
            user=mqtt_user,
            password=mqtt_password,
            keepalive=60,
        )
        self._client.set_callback(self._on_message)

    def _on_message(self, topic, msg):
        topic_str = topic.decode() if isinstance(topic, bytes) else topic
        msg_str = msg.decode() if isinstance(msg, bytes) else msg

        entity = self._cmd_topics.get(topic_str)
        if entity:
            entity.set_state(msg_str)
            if entity.on_command:
                entity.on_command(entity, msg_str)

    def register_entity(self, entity):
        """Add an entity to this device."""
        self._entities[entity.entity_id] = entity
        cmd_topic = entity.get_cmd_topic(self._base_topic)
        if cmd_topic:
            self._cmd_topics[cmd_topic] = entity

    def connect(self):
        """Connect to MQTT broker and subscribe to all command topics."""
        print("Connecting to MQTT: {}".format(self._client.server))
        self._client.connect()
        for topic in self._cmd_topics:
            self._client.subscribe(topic.encode())
            print("Subscribed: {}".format(topic))
        print("MQTT ready.")

    def publish_discovery(self):
        """Publish HA MQTT Discovery payloads for all registered entities."""
        for entity in self._entities.values():
            payload = entity.get_discovery_payload(self._base_topic)
            topic = "{}/{}/{}/{}/config".format(
                self.DISCOVERY_PREFIX,
                entity.component,
                self._device_id,
                entity.entity_id,
            )
            self._client.publish(topic.encode(), json.dumps(payload).encode(), retain=True)
            print("Discovery: {}".format(topic))

    def publish_states(self):
        """Publish current state of all entities to their state topics."""
        for entity in self._entities.values():
            state_topic = entity.get_state_topic(self._base_topic)
            state = entity.get_state()
            if state is not None:
                self._client.publish(state_topic.encode(), str(state).encode(), retain=True)

    def check_messages(self):
        """Process any pending incoming MQTT messages (non-blocking)."""
        self._client.check_msg()

    def loop(self):
        """Override in subclasses to implement device logic (sensor reads, control)."""
        pass
