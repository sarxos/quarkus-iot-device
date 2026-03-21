import utime
import config
from wifi_manager import WifiManager
from beczkochron import BeczkoChron

# How often to read the sensor and publish states (seconds)
PUBLISH_INTERVAL = 5


def main():
    # 1. Connect to WiFi
    wifi = WifiManager(config.WIFI_SSID, config.WIFI_PASSWORD)
    while not wifi.connect():
        print("WiFi failed - retrying in 5s...")
        utime.sleep(5)

    # 2. Create and connect the device
    device = BeczkoChron(
        device_id=config.DEVICE_ID,
        device_name=config.DEVICE_NAME,
        mqtt_host=config.MQTT_HOST,
        mqtt_port=config.MQTT_PORT,
        mqtt_user=config.MQTT_USER or None,
        mqtt_password=config.MQTT_PASSWORD or None,
        upper_level=config.DEFAULT_UPPER_LEVEL,
        lower_level=config.DEFAULT_LOWER_LEVEL,
        max_pump_time=config.DEFAULT_MAX_PUMP_TIME,
    )
    device.connect()

    # 3. Announce device and entities to Home Assistant
    device.publish_discovery()
    device.publish_states()

    # 4. Main loop
    print("Running. Publishing every {}s.".format(PUBLISH_INTERVAL))
    last_publish = utime.time()

    while True:
        # Reconnect WiFi if dropped
        if not wifi.is_connected():
            print("WiFi lost - reconnecting...")
            wifi.connect()

        # Process incoming MQTT messages (pump commands, parameter changes)
        device.check_messages()

        # Periodic sensor read + state publish
        now = utime.time()
        if now - last_publish >= PUBLISH_INTERVAL:
            device.loop()
            device.publish_states()
            last_publish = now

        utime.sleep_ms(100)


main()
