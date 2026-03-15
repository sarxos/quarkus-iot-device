# WiFi configuration
WIFI_SSID = "YourNetworkName"
WIFI_PASSWORD = "YourPassword"

# MQTT broker configuration (Home Assistant Mosquitto add-on or external broker)
MQTT_HOST = "192.168.1.100"
MQTT_PORT = 1883
MQTT_USER = ""
MQTT_PASSWORD = ""

# Device identity
DEVICE_ID = "beczkochron_01"
DEVICE_NAME = "Beczkochron"
DEVICE_MODEL = "BeczkoChron v1"
DEVICE_MANUFACTURER = "DIY"

# Default operating parameters
DEFAULT_UPPER_LEVEL = 80    # cm - level above which pump turns ON automatically
DEFAULT_LOWER_LEVEL = 20    # cm - level below which pump turns OFF automatically
DEFAULT_MAX_PUMP_TIME = 300  # seconds - max continuous pump runtime (safety cutoff)
