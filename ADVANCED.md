# Advanced Lab · 1.0.0-rc01

Standard and Advanced run side by side. Install the Advanced APK and open **Lab** in the header. No root, elevated grant, background service or new permission is needed. Advanced has its own sandbox. Standard does not include the experimental screen or modem adapter.

## Reproduce a connection problem

1. Open **Lab → Rules**. Keep the defaults for a first run or enable **Pause on alert** to freeze the sample that triggered a rule. Changing any rule clears the session. Rule settings are temporary.
2. Open **Session → Start**. Observe a stationary baseline before moving. The app checks every two seconds plus read time. This adds local radio polling, without launching a transfer test.
3. Read the timeline from the newest observation. Times are elapsed seconds since start, including pauses. The timeline holds the last 80 events. Counts cover the latest 60 seconds of the current continuous run at the last observation. Pause and resume retain the timeline and start new counters. A gap over six seconds breaks continuity.
4. Change one condition and compare. For weak Wi-Fi, move toward the router. For unstable mobile service, compare near a window. End the Lab session before using Map or running a paid-data transfer test. Closing the Lab or recreating the activity clears its state. Returning from a hidden activity resumes with a fresh baseline.
5. **Controls** opens supported Android screens for internet connectivity, Wi-Fi, mobile data settings and operator selection. Device hardware and available handlers determine which buttons are active. Some vendors display a more general screen. Review your existing settings before making changes. The app never selects another operator, locks a band, toggles roaming, switches SIMs or runs shell commands.

## Rules and evidence

| Rule | Default | Configurable range | Action |
| --- | --- | --- | --- |
| Weak Wi-Fi | RSSI below −75 dBm | −95 to −45 dBm | Suggest a closer test |
| Weak cellular | RSRP below −110 dBm | −130 to −75 dBm | Suggest a two-spot comparison |
| Missing internet validation | Three Wi-Fi or cellular samples | 2 to 10 readings, shared with power rules | Check sign-in and reconnect |
| Repeated changes | Three changes within 60 seconds | 2 to 8 transitions | Compare connections independently |

Weak signal requires consecutive comparable observations. Equality with a threshold is not weak. Signal, validation and repeated changes have separate switches. Alerts record an explanation and can automatically pause the session. Thresholds are heuristics. These actions require no network writes, data charges or messaging. Lab data stays in memory. Any separately enabled Developer Mode logging continues under its own rules.

Route transitions include Wi-Fi, mobile, VPN and offline states. An unknown route interrupts counting. A switch between two Wi-Fi access points may be invisible. Android validation does not measure throughput or packet loss.

For cellular type analysis, grant optional Phone access through SIMs and use mobile data on Android 11+ with an identifiable active subscription. Only consecutive LTE and NR data types for the same known active subscription are counted. Unknown data type, a different SIM or leaving mobile data interrupts the sequence. Android can report LTE for a 5G NSA connection. Sampling can miss brief changes. This is evidence about the reported data type, not proof of a tower handover.

## 5G and carrier aggregation

The live session includes [radio evidence](RADIO.md) from the same foreground monitor as the Radio tab. Pausing freezes these values with the rest of the sample. The switch counter uses the reported data type only. A display override changing from LTE CA to NSA does not count as a change of data technology.

## Extended radio readings

LTE CQI is a channel quality index. NR CSI-RSRP reports power in dBm. CSI-RSRQ and CSI-SINR are in dB. Signal arrays may include idle radios and cached readings. The modem card can use the default data subscription when the active one is unknown. Timing advance is shown as an index. The [Android NR API](https://developer.android.com/reference/android/telephony/CellSignalStrengthNr#getTimingAdvanceMicros()) uses a misleading method name. No distance or physical time is inferred. NR timing requires API 34+. A dash means unavailable, including sentinel values.

## Hardware validation remaining

Test a real LTE/NR transition with two operators, verify Android 10 fallback, compare SA and NSA against carrier evidence, repeat with an OEM that removes operator settings, exercise dual-SIM failover and measure battery impact. No physical modem command or privileged integration has been validated.
