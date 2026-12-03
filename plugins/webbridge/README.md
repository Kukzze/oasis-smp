# OasisWeb

Publishes a small JSON snapshot for the server website: online players, player levels and the public chat
feed. The snapshot is answered as the MOTD of a status ping on `bridge-port`, so the website can read it
through the normal game address without opening another port. Normal pings are not affected.

- Players with `oasisweb.hidden` and vanished players are left out.
- Coordinates written in chat are replaced with `[hidden]`.
- Health, idle time and dimension are only published when enabled in `config.yml`.
