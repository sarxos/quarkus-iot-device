import utime
import random
from ha_device import HADevice
from ha_entities import SensorEntity, SwitchEntity, NumberEntity


class BeczkoChron(HADevice):
    """
    Beczkochron - barrel liquid level monitor and pump controller.

    Entities exposed in Home Assistant:
      - liquid_level  : current liquid level [cm] (simulated; replace with real sensor later)
      - pump          : pump switch - manual ON/OFF + auto-control
      - max_pump_time : maximum continuous pump runtime [s] before auto-shutoff
      - upper_level   : level above which pump turns ON automatically [cm]
      - lower_level   : level below which pump turns OFF automatically [cm]

    Auto-control logic (runs every loop tick):
      1. If level > upper_level and pump is OFF  -> turn pump ON
      2. If level < lower_level and pump is ON   -> turn pump OFF
      3. If pump has been ON longer than max_pump_time -> emergency OFF
    """

    def __init__(self, device_id, device_name, mqtt_host, mqtt_port=1883,
                 mqtt_user=None, mqtt_password=None,
                 upper_level=80, lower_level=20, max_pump_time=300):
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

        # Simulated sensor state (random walk between 0-100 cm)
        self._sim_level = 50.0
        self._sim_direction = 1

        # Tracks when the pump was last turned on (for timeout protection)
        self._pump_start_time = None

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
        self._max_pump_time = NumberEntity(
            entity_id="max_pump_time",
            name="Max czas pompy",
            device_info=self._device_info,
            min_val=1, max_val=3600, step=1, unit="s",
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
        self._max_pump_time.set_state(max_pump_time)
        self._upper_level.set_state(upper_level)
        self._lower_level.set_state(lower_level)

        # Wire command callbacks
        self._pump.on_command = self._on_pump_command
        self._max_pump_time.on_command = self._on_number_command
        self._upper_level.on_command = self._on_number_command
        self._lower_level.on_command = self._on_number_command

        # Register all entities with the HADevice base
        for entity in [
            self._liquid_level,
            self._pump,
            self._max_pump_time,
            self._upper_level,
            self._lower_level,
        ]:
            self.register_entity(entity)

    # --- MQTT command callbacks ---

    def _on_pump_command(self, entity, value):
        print("Pump command: {}".format(value))
        if entity.is_on:
            self._pump_start_time = utime.time()
        else:
            self._pump_start_time = None

    def _on_number_command(self, entity, value):
        print("Parameter '{}' set to: {}".format(entity.name, value))

    # --- Simulation ---

    def _simulate_level(self):
        """Random-walk simulation of liquid level (0-100 cm)."""
        delta = (random.random() - 0.5) * 1.0  # +/-0.5 cm noise
        self._sim_level += delta + (self._sim_direction * 0.3)
        if self._sim_level >= 100.0:
            self._sim_direction = -1
        elif self._sim_level <= 0.0:
            self._sim_direction = 1
        self._sim_level = max(0.0, min(100.0, self._sim_level))
        return round(self._sim_level, 1)

    # --- Control logic ---

    def _control_pump(self, level):
        """Evaluate thresholds and timeout to auto-control the pump."""
        upper = self._upper_level.value
        lower = self._lower_level.value
        max_time = self._max_pump_time.value
        now = utime.time()

        # Safety timeout - turn off pump if runtime exceeded
        if self._pump.is_on and self._pump_start_time is not None:
            elapsed = now - self._pump_start_time
            if elapsed >= max_time:
                print("Pump timeout ({:.0f}s) - auto OFF".format(elapsed))
                self._pump.set_state(False)
                self._pump_start_time = None
                return

        # Auto ON: level rose above upper threshold
        if not self._pump.is_on and level > upper:
            print("Level {:.1f} > upper {:.0f} - auto ON".format(level, upper))
            self._pump.set_state(True)
            self._pump_start_time = now

        # Auto OFF: level dropped below lower threshold
        elif self._pump.is_on and level < lower:
            print("Level {:.1f} < lower {:.0f} - auto OFF".format(level, lower))
            self._pump.set_state(False)
            self._pump_start_time = None

    # --- Main loop tick ---

    def loop(self):
        """Called periodically from main.py to update sensor and run control logic."""
        level = self._simulate_level()
        self._liquid_level.set_state(level)
        self._control_pump(level)
