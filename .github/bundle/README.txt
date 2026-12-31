@EXAMPLE@

An example of a device written in Java with Quarkus IoT Device. What it does
and how it works is described here:

  https://github.com/sarxos/quarkus-iot-device/tree/@COMMIT@/examples/@EXAMPLE@

This package was built from commit @COMMIT@.


Running

  1. Copy config/application.properties.example to config/application.properties
     and set the address of the MQTT broker used by Home Assistant.

  2. Start the application in this directory, because it looks for the config
     directory in the place it is started from. @REQUIREMENT@

       @COMMAND@

  3. Open Settings > Devices & services > MQTT in Home Assistant. The device is
     already there.

Run this example on one computer at a time. Two copies have the same name on the
MQTT broker, so they disconnect each other, and the device keeps going offline
in Home Assistant. Stop the first copy before starting it somewhere else.

The panel, which is the page with the device known from the dev mode, is not in
this package. It controls the device without a login.

To upgrade, unpack a newer package over this one. It does not contain
config/application.properties, so the settings stay.
