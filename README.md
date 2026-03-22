# Beczkochron

Urządzenie ESP32 (MicroPython) monitorujące poziom cieczy w beczce i sterujące pompą.
Integruje się z Home Assistant automatycznie przez **MQTT Discovery** - nie wymaga żadnych
dodatkowych integracji ani plików YAML w HA.

## Wymagania

| Co | Wersja / uwagi |
|----|----------------|
| ESP32 z MicroPython | MicroPython v1.21+ |
| Home Assistant | dowolna aktualna wersja |
| Mosquitto broker | add-on HA lub zewnętrzny |
| HA: integracja MQTT | Settings -> Integrations -> MQTT |
| Python + `mpremote` | `pip install mpremote` (do wgrywania plików) |

## Konfiguracja

Edytuj `config.py` przed wgraniem na ESP32:

```python
WIFI_SSID = "NazwaSieci"
WIFI_PASSWORD = "HasloSieci"

MQTT_HOST = "192.168.1.100"   # IP twojego Home Assistant / brokera MQTT
MQTT_PORT = 1883
MQTT_USER = ""                 # jeśli broker wymaga auth
MQTT_PASSWORD = ""

DEVICE_ID = "beczkochron_01"  # unikalny identyfikator urządzenia
DEVICE_NAME = "Beczkochron"   # nazwa wyświetlana w HA
```

Parametry działania (opcjonalne, można zmieniać też z HA po uruchomieniu):

```python
DEFAULT_UPPER_LEVEL = 80    # cm - poziom powyżej którego pompa włącza się auto
DEFAULT_LOWER_LEVEL = 20    # cm - poziom poniżej którego pompa wyłącza się auto
DEFAULT_MAX_PUMP_TIME = 300  # s  - max czas ciągłej pracy pompy
```

## Wgrywanie na ESP32

### Opcja A: mpremote (zalecane)

```bash
# Wgraj wszystkie pliki projektu
mpremote connect /dev/ttyUSB0 cp config.py :config.py
mpremote connect /dev/ttyUSB0 cp boot.py :boot.py
mpremote connect /dev/ttyUSB0 cp wifi_manager.py :wifi_manager.py
mpremote connect /dev/ttyUSB0 cp ha_entities.py :ha_entities.py
mpremote connect /dev/ttyUSB0 cp ha_device.py :ha_device.py
mpremote connect /dev/ttyUSB0 cp beczkochron.py :beczkochron.py
mpremote connect /dev/ttyUSB0 cp main.py :main.py

# Zresetuj urządzenie
mpremote connect /dev/ttyUSB0 reset
```

Lub wszystkie naraz (bash):

```bash
for f in config.py boot.py wifi_manager.py ha_entities.py ha_device.py beczkochron.py main.py; do
  mpremote connect /dev/ttyUSB0 cp $f :$f
done
mpremote connect /dev/ttyUSB0 reset
```

### Opcja B: ampy (starsza metoda)

```bash
pip install adafruit-ampy
for f in config.py boot.py wifi_manager.py ha_entities.py ha_device.py beczkochron.py main.py; do
  ampy --port /dev/ttyUSB0 put $f
done
```

## Konfiguracja Home Assistant

1. Zainstaluj add-on **Mosquitto broker** (jeśli nie masz MQTT)
2. W HA: **Settings -> Integrations -> Add -> MQTT**
3. Wprowadź adres brokera, port 1883
4. Po uruchomieniu ESP32 urządzenie pojawi się automatycznie w **Settings -> Devices**

## Encje urządzenia

| Encja | Typ | Opis |
|-------|-----|------|
| Poziom cieczy | Sensor | Aktualny poziom [cm] - symulacja (docelowo HC-SR04) |
| Pompa | Switch | Stan pompy - ON/OFF z możliwością ręcznego przełączenia |
| Max czas pompy | Number | Max czas pracy pompy zanim auto-wyłączenie [s] |
| Górny poziom | Number | Poziom powyżej którego pompa włącza się automatycznie [cm] |
| Dolny poziom | Number | Poziom poniżej którego pompa wyłącza się automatycznie [cm] |

## Logika sterowania pompą

```
poziom > górny próg  AND  pompa OFF  ->  auto ON
poziom < dolny próg  AND  pompa ON   ->  auto OFF
pompa ON dłużej niż max_pump_time    ->  auto OFF (zabezpieczenie)
```

Ręczne sterowanie z HA (przycisk ON/OFF na encji Pompa) ma pełny priorytet.

## Struktura plików

```
ha-beczkochron/
|-- config.py           # Konfiguracja WiFi, MQTT, parametrów urządzenia
|-- boot.py             # MicroPython boot (minimalne)
|-- wifi_manager.py     # Łączność WiFi + auto-reconnect
|-- ha_entities.py      # Klasy encji: SensorEntity, SwitchEntity, NumberEntity
|-- ha_device.py        # HADevice - MQTT discovery, pub/sub, abstrakcja HA
|-- beczkochron.py      # BeczkoChron - logika urządzenia + symulacja czujnika
`-- main.py             # Entry point - WiFi -> MQTT -> discovery -> pętla główna
```

## Wymiana symulacji na prawdziwy czujnik

W `beczkochron.py`, metoda `_simulate_level()` zwraca losową wartość.
Aby podłączyć prawdziwy czujnik (np. HC-SR04 / JSN-SR04T):

```python
def _read_sensor(self):
    # Przykład dla HC-SR04 z biblioteką hcsr04:
    from hcsr04 import HCSR04
    sensor = HCSR04(trigger_pin=5, echo_pin=18)
    return sensor.distance_cm()
```

Zastąp wywołanie `self._simulate_level()` przez `self._read_sensor()` w metodzie `loop()`.
