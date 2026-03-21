import network
import utime


class WifiManager:
    def __init__(self, ssid, password):
        self._ssid = ssid
        self._password = password
        self._wlan = network.WLAN(network.STA_IF)

    def connect(self, timeout=20):
        self._wlan.active(True)
        if self._wlan.isconnected():
            return True

        print("Connecting to WiFi: {}".format(self._ssid))
        self._wlan.connect(self._ssid, self._password)

        start = utime.time()
        while not self._wlan.isconnected():
            if utime.time() - start > timeout:
                print("WiFi connection timeout!")
                return False
            utime.sleep(0.5)

        print("WiFi connected: {}".format(self._wlan.ifconfig()[0]))
        return True

    def is_connected(self):
        return self._wlan.isconnected()

    def ensure_connected(self):
        if not self.is_connected():
            return self.connect()
        return True
