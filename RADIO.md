# Reading 5G and carrier aggregation evidence

Both editions · 0.10.0-alpha01

## Try it

1. Open **Radio**. On Android 11 or newer, use **Manage access in SIMs** to allow optional Phone access. The app never requests location for this feature. Android 10 retains raw measurements only.
2. Check the connection route. With Wi-Fi or a VPN active, the cellular report may describe an idle radio. For a mobile comparison, select the intended data SIM in Android and switch off Wi-Fi and VPN yourself.
3. Compare an idle reading with a second reading during normal data use. An optional speed test consumes data. Neither the Radio tab nor the Lab initiates a transfer. Allow time for callbacks after a SIM or network change.
4. **Advanced → Lab → Session** shows the same indicators when sampling. **Dev → Events** records changes while enabled. The first callback can take several seconds. A missing signal does not establish that a hardware feature is unsupported.

## Interpretation

| Evidence | Interpretation |
| --- | --- |
| Data type NR | Consistent with 5G standalone. SignalPilot shows SA likely. This does not verify user traffic or the carrier's core network configuration. |
| Data type LTE with NSA or legacy NSA mmWave display | 5G non-standalone indicated. Android may signal dual connectivity capability even if NR is idle. |
| Data type LTE with LTE CA display | Android indicates LTE carrier aggregation. No component band IDs or throughput estimate are inferred. |
| LTE Advanced Pro or NR Advanced display | Branding information. Neither by itself identifies active aggregation, frequency range or standalone operation. |
| Multiple serving bandwidths | Possible aggregation or dual connectivity. Separate equal widths are retained. Android supplies no per-entry traffic or technology attribution here. |
| One or zero serving bandwidths | Insufficient to exclude aggregation. |
| Conflicting display base and data type | The observations can arrive at different times. Wait for the next update. Aggregation stays unconfirmed. |
| Missing data type | Active SIM unknown, access restricted, different technology, or no data type available. Never infer SA or NSA from raw RSRP alone. |

The display base and indicator come from [TelephonyDisplayInfo](https://developer.android.com/reference/android/telephony/TelephonyDisplayInfo). Data type comes from [TelephonyManager](https://developer.android.com/reference/android/telephony/TelephonyManager#getDataNetworkType()). Bandwidths come from [ServiceState](https://developer.android.com/reference/android/telephony/ServiceState#getCellBandwidths()) in kHz and are displayed in MHz. The SDK accepts up to 32 entries in the range 1–400,000 kHz. This filter rejects unavailable values. It is not a list of valid band combinations.

## Developer and SDK notes

Use one NetworkMonitor per foreground owner. On the main thread call `watchRadio(activeSubscription)` with the current handle from `activeDataId()` before sampling. Recheck it on each poll. Read `sample().evidence` on a worker thread and call `stopWatching()` on the main thread when the foreground session ends. The app registers a PhoneStateListener on Android 11 and a TelephonyCallback on Android 12+. The listener stores only display values and reported bandwidths. A changed subscription discards the old binding. A change during a poll invalidates that sample.

The Android app consumes this information for both editions. When mobile data reports LTE or NR, scoring and the indoor map use the matching signal type. A known type with no matching power reading stays blank. If unavailable, raw LTE/NR measurements retain the earlier fallback behavior.

REST, WebSocket, JSON and CSV use the same fields. `radioMode` is UNKNOWN, LTE, NR, NSA or CONFLICT. `aggregation` is UNKNOWN, LTE_CA or MULTIPLE. These fields describe the cellular report, including when the overall route is Wi-Fi. Use the separate route field before interpreting them. No operator, SIM handle or cell ID is added.

## Physical validation checklist

Compare the same subscription at idle and under load, including LTE CA, LTE-only, NSA and standalone service. Check loss of service, permission denial, SIM swaps, return from background, Wi-Fi and VPN. Use a second modem vendor and Android 11 hardware to verify legacy callback behavior. Validate actual traffic and carrier configuration independently before treating any indicator as confirmation.
