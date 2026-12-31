# SignalPilot developer guide

Open **Dev → Enable Developer Mode**. The switch starts off in a fresh process. Monitoring is opt-in and remains active across tabs while the activity is visible. The separate **Start local API** button enables authenticated clients.

## Data lifecycle

| Data | Retention |
| --- | --- |
| Live samples | Last 300, roughly two seconds apart while visible, six seconds in Battery Saver, in memory |
| Network events | Last 100, in memory |
| Completed speed tests | Latest 100 recorded while enabled, in app-private Room storage |
| Session token | In memory until API stop or activity stop |
| Files | Saved by the Android document picker to your chosen provider |

Use **Clear logs and history → Delete** to erase developer records. New samples begin immediately if monitoring remains on. Disabling monitoring stops the server and discards the in-memory window. It leaves the Room records available for the next session. Delete exported copies separately. SIM comparison cards and coverage maps have independent controls.

Events describe observations across successive foreground samples. Availability changes in LTE or NR readings cannot prove a bearer handover. A gap while the app was hidden can also contain changes. History subtracts the previous test of the same route type from the newest test. Negative latency change means lower delay. Only matching ICMP or TCP methods are compared. Route type alone cannot identify an operator or Wi-Fi network.

## Connect locally

For a visual client see the [desktop setup](desktop/README.md).

1. On **Dev → Live**, tap **Start local API**, then **Token**. Keep SignalPilot open. The server listens on IPv4 loopback at port 8765 using Ktor CIO. It has no LAN listener.
2. Supply an HTTP header of the form `Authorization: Bearer <session-token>` for each request, including the WebSocket upgrade. Tokens are generated afresh on every start. Missing or incorrect credentials return HTTP 401. Never put the token in a URL.
3. From a trusted computer with USB debugging enabled, optionally use `adb forward tcp:8765 tcp:8765`. Only use a trusted local machine. The loopback HTTP and WebSocket transports do not add TLS. Avoid exposing them through a network proxy.
4. Run `python -m pip install websockets==16.0` and `python tools/check_api.py` with Python 3.10+ to check REST, CSV, JSON, stream updates and unauthenticated access. Enter the token at the hidden prompt. Wait for at least one sample before running the check.
5. Tap **Stop API** when finished. Remove any bridge with `adb forward --remove tcp:8765`. Leaving the activity, including opening a full-screen document picker, can stop the API. Restart it to obtain a new token.

All routes are read-only. No API endpoint starts a speed test, changes settings or runs commands.

| Method | Path | Response |
| --- | --- | --- |
| GET | /v1/live | Latest JSON sample, or 204 before first sample |
| GET | /v1/events | JSON event array, oldest first |
| GET | /v1/tests | JSON speed tests, newest first |
| GET | /v1/export.json | JSON array of samples, events and tests |
| GET | /v1/export.csv | Same groups with a shared header |
| WebSocket | /v1/stream | Latest sample on connection followed by updates as JSON text frames |

## Export format

Use **Dev → Live → Export & storage** for manual export with the API off. Files contain the same groups as API exports. Each row includes `kind` and Unix epoch `timeMs`. Missing measurements use JSON null or empty CSV fields. Fields unrelated to a row kind can be omitted from JSON.

- **sample** includes route, Android validation and captive portal flags, heuristic score, Wi-Fi RSSI and first available LTE and NR records. Power is dBm. Quality and noise ratios are dB. Cellular readings can appear on Wi-Fi.
- **event** includes a short description of the observed change. Radio mode and aggregation status changes are report transitions. A data SIM change may also cause them.
- v0.10 adds `dataType`, `displayBase`, `displayHint`, `radioMode`, `aggregation` and `bandwidthsKhz` to samples. Bandwidths are a pipe-separated string of kHz values or null. See [radio evidence](RADIO.md). No subscription handle is exported.
- **test** includes route, ICMP or TCP probe type, download and upload Mbps, latency, jitter and DNS time in milliseconds, and ICMP loss percentage when available.

No SSID, operator label, SIM handle, IMEI, IMSI, GPS or bearer token is included. Timestamps and signal patterns may still be sensitive. Review files before sharing.
