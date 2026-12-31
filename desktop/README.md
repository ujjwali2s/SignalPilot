# SignalPilot desktop

The same React interface runs in a Tauri window or a local browser. It reads a SignalPilot JSON export offline or polls the authenticated phone export every three seconds. Session credentials and measurements stay in memory. Disconnect clears the dashboard. No LAN listener or external hosting is needed.

## From a packaged copy

Extract the entire Windows ZIP with WebView2Loader.dll next to the executable. Run signalpilot-desktop.exe on Windows with WebView2, or run `python serve.py` beside the dist folder with Python 3.10+ and open http://127.0.0.1:8865/ on the same machine. Ctrl+C stops the browser server. Open JSON accepts a Developer Mode JSON export up to 2 MB. A compatibility report has a different format.

## USB live connection

1. Connect one trusted USB device. Enable Developer Mode in SignalPilot, start the local API and reveal Token. Keep SignalPilot visible.
2. Run `adb -d forward --no-rebind tcp:8765 tcp:8765`. If the port is taken, resolve that conflict first. Do not send your token to another service.
3. Enter the session token in the dashboard and connect. Chart points are spaced by sample order. Hover for timestamps. The latest 90 observations appear, with up to eight recent tests and events.
4. Disconnect, stop the phone API and run `adb -d forward --remove tcp:8765`. Remove only the forwarding rule you created.

## Build from source

From desktop with Node 22.12+ or 24 run `npm ci` and `npm run build`. Use `python -B -m unittest discover` for browser server checks. For the native build install a Tauri 2 development toolchain including Rust and the platform linker, then run `npm run native`. The executable appears in src-tauri/target/release. No installer or signing credentials are included.
