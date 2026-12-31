# SignalPilot competitive analysis

31 December 2026 · Android · Decision record before v0.9 implementation

## Decision

Prioritize a foreground troubleshooting session that explains repeated changes, records the observation behind each suggestion and lets a person open the relevant system control. Keep Standard available as a separate install. An engineer should be able to ask “did my route change, did Android lose internet validation, or did a cellular reading disappear?” and get three distinct answers.

The first audience is a person whose connection drops during calls, followed by a dual-SIM user comparing two locations and a developer reproducing a problem. Drive testing, public tower mapping and model-specific radio locking require distinct data and hardware. Defer them.

## Scope and confidence

This is a desk review of publisher descriptions, Play Data safety declarations, Android references and selected open-source files. SignalPilot baseline is the local 0.8.0-alpha01 source, particularly NetworkMonitor, Doctor, Telemetry, SimComparison, SpeedTest, DeviceCatalog and LocalApi. No competing APK was installed or benchmarked. Listings can vary by country, version, plan and handset. A blank in the evidence means unconfirmed. Store privacy statements are developer declarations, not traffic audits. No relative accuracy, battery, speed or unique-market claim follows from this review.

NetMonitor here means Parizene's com.parizene.netmonitor. Network Cell Info uses the public Lite listing. Paid and Pro features have not been independently tested. Links in the next section are the evidence for the comparison table.

## Four product comparisons

### NetMonster

[Publisher listing and release notes](https://play.google.com/store/apps/details?id=cz.mroczis.netmonster&hl=en) · [Open-source core](https://github.com/mroczis/netmonster-core)

- Strongest fit for the question “which radio and cell am I seeing?” Serving and neighboring identifiers, channels, bands, signal quality, mapping, export and aggregation make this the RF reference. The listing distinguishes 5G deployment signaling from active use. Release notes mention root-dependent locks on Pixel devices. Coverage across modems remains untested here.
- Play displays ads and in-app purchases. Its declaration distinguishes potential sharing, including location and app activity, from collection. Check the listing directly before comparing consent flows.
- SignalPilot lacks neighbor cells, RF bands, tower correction and comparable aggregation evidence. Its Android signal snapshots cannot establish the serving bearer. Add quality detail with units and an explicit missing state. Keep a separate technology timeline tied to one data subscription. Do not promote an NR reading to a confirmed 5G handover.

### Network Cell Info Lite & WiFi

[Publisher listing, plan references and Data safety](https://play.google.com/store/apps/details?id=com.wilysis.cellinfolite&hl=en)

- Closest consumer overlap. Gauges and raw views, roughly one-second monitoring, dual-SIM readings, speed, ping, jitter, plots, export and location-based signal history address many of the same needs. A personal and crowdsourced best-signal finder competes directly with “find a better spot.” Opt-in weak-signal reporting gives the user a contribution path.
- The listing distinguishes Lite, a paid edition and Pro. It declares possible collection and sharing involving location and personal information. Feature availability beyond Lite needs device-level verification.
- SignalPilot's two-second samples and manual 4 × 4 indoor grid are less automated. The grid avoids geographic coordinates. Its most useful next step is repeatable before/after evidence for the same room. Keep speed tests explicit because they transfer data. A good RSSI alone cannot diagnose upstream congestion.

### CellMapper

[Publisher listing and permission descriptions](https://play.google.com/store/apps/details?id=cellmapper.net.cellmapper&hl=en&gl=US) · [Public map](https://www.cellmapper.net/map)

- Strongest fit for coverage exploration and contributing drive data. Its coverage and sector views, frequency tools, dual-SIM handling and crowdsourced records benefit from a shared geographic dataset. Published data can take time to appear. A coverage estimate should not be presented as an exact physical installation.
- Play shows ads and in-app purchases. The publisher describes location for mapping, internet for uploads and downloads, and possible collection of location and device identifiers. Its listing declares no third-party sharing.
- SignalPilot's catalog describes handset capabilities. It has no tower dataset. Keep reports independent of position, network identifiers and operators. Separate manufacturer claims from observed API availability. A community handset report does not establish local coverage.

### Netmonitor by Parizene

[Publisher listing, controls and Data safety](https://play.google.com/store/apps/details?id=com.parizene.netmonitor&hl=en)

- Broad field toolkit. Neighbor information, bandwidths, bands, signal charts, background sessions, multiple SIMs, tower grouping, external site data, CSV/KML, Wi-Fi channels and antenna alignment cover both indoor and field work.
- The listing describes LTE and band controls through firmware menus on particular devices. It explicitly limits availability. The Play declaration includes location and financial information under potential collection and states no third-party sharing.
- SignalPilot has no background survey or KML workflow. A general control labeled “lock 5G” would imply undocumented compatibility. Offer only system settings actions that Android can handle, explicitly initiated by the user. Surface unavailable actions. Keep automation local and reversible.

## Capability matrix

“Unconfirmed” means the reviewed sources did not establish the workflow. It is not a negative product claim.

| User problem | NetMonster | Network Cell Info Lite | CellMapper | Netmonitor | SignalPilot v0.8 |
| --- | --- | --- | --- | --- | --- |
| Investigate RF | Serving, neighbors, aggregation | Gauges, raw cell detail | Bands, frequencies, sectors | Neighbors, channels, bandwidth | LTE and NR power and quality, Wi-Fi RSSI |
| Investigate 5G | Deployment and transmission distinction | Network type statistics | SA/NSA and map recording | SA/NSA monitoring | NR observations only |
| Find a better spot | Cell map and logs | Personal and shared history | Crowd coverage | Tower and Wi-Fi tools | Coordinate-free manual grid |
| Explain call or game delay | End-to-end test unconfirmed | Ping, jitter, speeds | End-to-end test unconfirmed | Speed test advertised | Echo or TCP delay, variation, DNS, short transfer tests |
| Compare subscriptions | Subscription-aware SDK | Dual gauges | Dual SIM | Multi-SIM where available | Manual sequential test per active data SIM |
| Work with records | Filter and export | History export | Upload for map processing | Background CSV and KML | Opt-in Room history, JSON/CSV, authenticated loopback API |
| Change settings | Selected root features | Unconfirmed | Unconfirmed | Firmware-specific controls | No network writes |
| Custom local rules | Unconfirmed | Unconfirmed | Unconfirmed | Unconfirmed | No rule engine |

## Source review and reuse decisions

Repository licenses below identify upstream declarations only. No third-party source is proposed for copying. The reference links pin the inspected files so a later reviewer can reproduce the comparison.

| Project | Evidence from implementation | Decision for SignalPilot |
| --- | --- | --- |
| [NetMonster Core](https://github.com/mroczis/netmonster-core) · Apache-2.0 | [NetMonster.kt](https://github.com/mroczis/netmonster-core/blob/e6acc933743efe75db0d500b5ef7a71fc6ca7b54/library/src/main/java/cz/mroczis/netmonster/core/NetMonster.kt) separates cell, signal and registration merging. The README discusses inferred results and hidden APIs. | Evaluate separately for a future location-consented RF mode. Keep v0.9 on public APIs. Treat the SDK license separately from the consumer app. |
| [Network Survey](https://github.com/christianrowlands/android-network-survey) · Apache-2.0 | [NetworkSurveyService.java](https://github.com/christianrowlands/android-network-survey/blob/27313262ce10a7aec8d1539ebc174ff88ade0ae7/networksurvey/src/main/java/com/craxiom/networksurvey/services/NetworkSurveyService.java) manages listeners and stream lifecycles. Its README lists local records, MQTT, gRPC and community destinations. | Developer streaming already exists elsewhere. Preserve explicit session boundaries and loopback-only defaults. Defer managed fleet collection and external brokers. |
| [WiFiAnalyzer](https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer) · GPL-3.0 | [ChannelRating.kt](https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer/blob/250e4761ab59344cfa7ef057d8211b63e46da206/app/src/main/kotlin/com/vrem/wifianalyzer/wifi/model/ChannelRating.kt) evaluates overlapping networks and signal strength. | Current single-link RSSI cannot identify a crowded channel. Recommend a distance comparison and avoid channel-selection claims. Keep this code independent. |
| [LibreSpeed](https://github.com/librespeed/speedtest) · LGPL-3.0 | [speedtest_worker.js](https://github.com/librespeed/speedtest/blob/e9f1cebbc0fc99b430b40cab1192efcba78f551d/speedtest_worker.js) separates test phases, timing and telemetry controls. The repository offers deployment options including Docker. | Evaluate a self-hosted endpoint later. Keep existing short Cloudflare tests labeled by method and payload. Never compare an ICMP baseline directly with TCP timing. |

## Scenario priorities

| Symptom | What the evidence can establish | v0.9 decision | Remaining uncertainty |
| --- | --- | --- | --- |
| Full bars, poor performance | Good power, adverse quality or Android validation loss | Explain the observation, propose a controlled test | Congestion vs DNS vs server load requires further testing |
| Drops while moving | Default transport changed repeatedly | Count transitions in a rolling window and show direction | Polling misses short changes and same-transport AP changes |
| 5G icon fluctuates | Android reported LTE or NR for a particular data subscription | Count only consecutive known LTE/NR changes on the same subscription | NSA can retain LTE as the base network |
| Weak indoor coverage | Repeated weak RSSI or RSRP on comparable samples | Adjustable persistence and threshold, compare another spot | Antenna orientation, walls and load vary |
| Different dual SIM behavior | Tests can be associated with the active SIM on supported devices | Reset technology evidence across a SIM change | Standby readings can be stale |
| Root and device controls | Android exposes selected settings screens and restricted APIs | Separate Advanced app, explicit settings handoff | OEM UI and privileged support vary |

## Platform limits and release decisions

[TelephonyManager](https://developer.android.com/reference/android/telephony/TelephonyManager#setAllowedNetworkTypesForReason(int,long)) documents carrier or privileged access for allowed network type changes. [TelephonyDisplayInfo](https://developer.android.com/reference/android/telephony/TelephonyDisplayInfo) explains display overrides including LTE with NR dual connectivity. [LTE signal metrics](https://developer.android.com/reference/android/telephony/CellSignalStrengthLte) include CQI and timing advance, with missing data possible. [Settings actions](https://developer.android.com/reference/android/provider/Settings) depend on installed handlers.

1. Ship separate installable Standard and Advanced debug artifacts. Keep the original package for upgrades. Advanced is opt-in with a distinct package and no new privileged permissions.
2. Build an in-memory foreground session with bounded events, explicit reset, extended raw readings and user-set alert rules. Do not run speed tests automatically. Keep session data away from exports unless explicitly designed for them.
3. Test unknown and sentinel values, different SIMs, gaps, noisy thresholds, repeat suppression, cancellation and unavailable settings. Verify both builds and package permissions. Check the UI on an emulator. Real evidence of radio switching requires hardware.
4. Defer direct privileged writes until a specific device, entitlement, rollback path and physical validation exist. Also defer public tower crowdsourcing, background scans and Wi-Fi channel rankings.

## Comparative validation plan before release

Use the same Android build, SIM plan, location, time window and device orientation for each app. Record app versions, permissions, paid tier and enabled logging. Repeat on a second modem vendor. Test one variable per run. Do not publish device IDs or tower locations.

- **Indoor** — three runs at four marked positions. Compare repeatability of best spot and missing-reading rate. Record elapsed steps to a useful recommendation.
- **Switching** — compare timestamps against a controlled Wi-Fi disconnect and reconnect, separately from a known cellular transition. Record missed transitions, false positives per hour, and how often data type is unknown. Check an NSA phone and dual SIM swap.
- **Performance** — alternate test order. Record endpoints, payload, protocol and median of five runs. Avoid absolute rankings across dissimilar methods.
- **Privacy and battery** — compare permission prompts, idle traffic, opt-in destinations and battery change over equal foreground sessions. Repeat with telemetry off and on. Verify tokens, raw identifiers and location never enter public reports.
- **Usability** — ask a non-expert to explain a failed video call, find a better position and revert a setting. Record incorrect conclusions and unintended changes. Treat these as proposed experiments until physical testing is complete.
