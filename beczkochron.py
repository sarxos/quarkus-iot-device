import utime
import random
from ha_device import HADevice
from ha_entities import SensorEntity, SwitchEntity, NumberEntity


class BeczkoChron(HADevice):
    """
    Beczkochron - barrel liquid level monitor and pump controller.

    Entities exposed in Home Assistant:
      - liquid_level  : current liquid level [cm] (simulated; replace with real sensor later)
      - pump          : pump switch - manual ON/OFF
      - upper_level   : level above which pump turns ON automatically [cm]
      - lower_level   : level below which pump turns OFF automatically [cm]
    """

    def __init__(self, device_id, device_name, mqtt_host, mqtt_port=1883,
                 mqtt_user=None, mqtt_password=None,
                 upper_level=80, lower_level=20):
        super().__init__(
            device_id=device_id,
            device_name=device_name,
            mqtt_host=mqtt_host,
            mqtt_port=mqtt_port,
            mqtt_user=mqtt_user,
            mqtt_password=mqtt_password,
            manufacturer="DIY",
            model="BeczkoChron v1",
        )

        # Simulated sensor state
        self._sim_level = 50.0

        # --- Entity definitions ---
        self._liquid_level = SensorEntity(
            entity_id="liquid_level",
            name="Poziom cieczy",
            device_info=self._device_info,
            unit="cm",
        )
        self._pump = SwitchEntity(
            entity_id="pump",
            name="Pompa",
            device_info=self._device_info,
        )
        self._upper_level = NumberEntity(
            entity_id="upper_level",
            name="Górny poziom",
            device_info=self._device_info,
            min_val=0, max_val=200, step=1, unit="cm",
        )
        self._lower_level = NumberEntity(
            entity_id="lower_level",
            name="Dolny poziom",
            device_info=self._device_info,
            min_val=0, max_val=200, step=1, unit="cm",
        )

        # Set initial parameter values
        self._upper_level.set_state(upper_level)
        self._lower_level.set_state(lower_level)

        # Wire command callbacks
        self._pump.on_command = self._on_pump_command
        self._upper_level.on_command = self._on_number_command
        self._lower_level.on_command = self._on_number_command

        # Register all entities with the HADevice base
        for entity in [
            self._liquid_level,
            self._pump,
            self._upper_level,
            self._lower_level,
        ]:
            self.register_entity(entity)

    # --- MQTT command callbacks ---

    def _on_pump_command(self, entity, value):
        print("Pump command: {}".format(value))

    def _on_number_command(self, entity, value):
        print("Parameter '{}' set to: {}".format(entity.name, value))

    # --- Simulation ---

    def _simulate_level(self):
        """Random simulation of liquid level (0-100 cm)."""
        self._sim_level = random.random() * 100.0
        return round(self._sim_level, 1)

    # --- Main loop tick ---

    def loop(self):
        """Called periodically from main.py to update sensor."""
        level = self._simulate_level()
        self._liquid_level.set_state(level)
