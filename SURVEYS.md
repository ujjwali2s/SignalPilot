# Indoor surveys

Use Map → Edit plan. Give the floor a short name without an address. Choose 2–6 columns and 2–8 rows. Tap unused squares to exclude them before taking any readings. Resizing resets exclusions. Keep the same grid orientation and spacing throughout the survey.

1. Select LTE, NR or Wi-Fi. Wait at each spot for the reading to settle and tap once. Tapping again overwrites that spot in that layer. A blank value means Android supplied no usable measurement. Some measurements are cached or from an idle radio.
2. Walk the room with the same phone orientation and network. Save a separate survey for each operator or access point. SignalPilot does not identify the network for you.
3. Red marks potential dead zones below −75 dBm Wi-Fi or −110 dBm cellular. Verify internet access and repeat the measurement before drawing conclusions. The highest measured signal is highlighted in text. A strong reading alone cannot establish throughput.
4. For Wi-Fi, measure at least three spots including a weak one. The suggested router trial minimizes weighted squared grid distance, counting weak spots twice. Excluded spots cannot be suggested. Wall materials, outlets, physical scale and interference can affect the best placement.
5. Save map creates a private snapshot with all layers, geometry, name and save time. Use Fresh survey to keep the layout and remove working readings. After retesting, tap Compare on a saved survey. The result is the average dB change across common measured spots on the selected layer. The name, dimensions and exclusions must match. Positive means stronger. Open loads a saved copy. Delete removes the selected snapshot. Unsaved edits live only in the session.
6. Export PNG writes the active layer to the Android document provider you choose. The picture includes the plan name and readings. A cloud-backed provider can upload it. Delete exported copies separately.

## Wi-Fi channels

Radio → Wi-Fi channel analyzer → Read cached channels. Android may ask for precise location. The app does not request coordinates or start a new scan. It uses recent Android scan results up to 120 seconds old, discarding network names and addresses. No scan database or API export is created.

Primary counts entries on that frequency. Overlap counts entries whose nominal band intersects a 20 MHz channel centered there. The chart adds max(1, dBm + 100) for each overlapping signal. It includes the current router. For 80+80 only the first segment is used. Adjacent channel leakage and airtime are unmeasured. For 2.4 GHz the app compares channels 1, 6 and 11. Confirm local availability in your router settings and retest. On 5 and 6 GHz only observed primaries appear. Missing results can mean disabled location services, denied permission or an empty cache.
