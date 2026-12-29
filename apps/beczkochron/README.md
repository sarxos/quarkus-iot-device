# beczkochron

Barrel level monitor with pump control, a full application built on the Home Assistant extension
(`quarkus-home-assistant`).

This file shows how to run Beczkochron in production with good security. Use the same steps for
any application that has a web page or the service panel.

## What is protected

The web page (`index.html`) shows the barrel and switches the pump over the WebSocket endpoint
`/ws/device`. In production both need a login:

- the page asks for Basic login (`quarkus.http.auth.permission.beczkochron` in
  `application.properties`),
- the endpoint refuses a handshake without a login (401) and a page from another origin (403),
- the browser sends the Basic credentials of the page with the handshake, so the page connects
  after one login.

Dev mode and tests need no login.

## Users with hashed passwords

Users live in a private file `config/application.properties` in the working directory of the
application. Every directory named `config` is ignored by git, so the file never goes to the
repository. Without this file nobody can log in. The application starts, but the page asks for a
password that no user has.

Never keep passwords as plain text. Beczkochron uses the default of
`quarkus-elytron-security-properties-file`: the file keeps a hash, and the algorithm is SHA-512
(`quarkus.security.users.embedded.algorithm = digest-sha-512` in `application.properties`). The
hash is the hex form of `SHA-512(<user>:<realm>:<password>)`, and the realm is `Quarkus` by
default.

Make the hash without leaving the password in the shell history:

```bash
read -rsp 'Password: ' PASSWORD && printf '%s' "operator:Quarkus:$PASSWORD" | sha512sum | cut -d' ' -f1; unset PASSWORD
```

Example `config/application.properties` with one user `operator` and the password `change-me`
(do not use this password, make your own hash):

```properties
# Private configuration of Beczkochron. Never commit this file.

# User "operator", the value is the hex SHA-512 of operator:Quarkus:<password>.
%prod.quarkus.security.users.embedded.users.operator = 872033d09d43706640286adb5173eb1c96ac4c4443b43bfd445a644b4946812fdaff7eaa7ae078c79caf48b1b194e7ac4342a9cf2a75d3ed26ee78a182ea7693
%prod.quarkus.security.users.embedded.roles.operator = operator

# Only users with this role may open the endpoint /ws/device. Without the key any user who logged
# in may open it.
%prod.quarkus.iot-device.access.roles-allowed = operator

# MQTT login of the application.
%prod.mp.messaging.connector.smallrye-mqtt.username = beczkochron
%prod.mp.messaging.connector.smallrye-mqtt.password = <MQTT password>
```

Let only the user that runs the application read the file:

```bash
chmod 600 config/application.properties
```

The MQTT password is plain text, because the application sends it to the broker. The file
permissions protect it.

## Transport

Basic sends the user and the password with every request. Over plain HTTP anyone in the network
can read them. Use HTTP only in a trusted home network. Otherwise put the application behind a
reverse proxy with TLS, for example nginx or Traefik, and turn on the proxy support of Quarkus, so
the endpoint sees the host name of the page:

```properties
%prod.quarkus.http.proxy.proxy-address-forwarding = true
%prod.quarkus.http.proxy.enable-forwarded-host = true
```

These keys configure the endpoint: `quarkus.iot-device.ws.enabled`,
`quarkus.iot-device.ws.allow-anonymous`, `quarkus.iot-device.access.allowed-origins`,
`quarkus.iot-device.access.allowed-hosts` and `quarkus.iot-device.access.roles-allowed`.

## Checklist

- [ ] `config/application.properties` exists, has hashed passwords and mode 600.
- [ ] Every user has a role, and `quarkus.iot-device.access.roles-allowed` names it.
- [ ] The application runs behind TLS, or only in a trusted network.
- [ ] `quarkus.iot-device.ws.allow-anonymous` is not set.
- [ ] `quarkus.iot-device.overrides.enabled` is false once a real sensor drives the pump, so
      nobody can hold the level sensor at a fake value.
