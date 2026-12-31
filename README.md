# SignalPilot

**Understand your network. Find better connectivity.**

[![CI](https://github.com/ujjwali2s/SignalPilot/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/ujjwali2s/SignalPilot/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/license-Apache%202.0-167c68)](LICENSE)
[![Contributors welcome](https://img.shields.io/badge/contributions-welcome-167c68)](CONTRIBUTING.md)

SignalPilot helps you investigate why a connection feels slow even with full signal bars. Check live radio readings, compare SIMs, map weak rooms and test latency. The Android app, Kotlin SDK and desktop dashboard share a privacy-first design. No account or mandatory cloud service.

**[Get the release candidate](https://github.com/ujjwali2s/SignalPilot/releases) · [Contribute](CONTRIBUTING.md) · [Find a first issue](https://github.com/ujjwali2s/SignalPilot/contribute) · [Join Discussions](https://github.com/ujjwali2s/SignalPilot/discussions)**

## Help build SignalPilot

We welcome Android developers, network engineers, translators, designers and people who can test on real handsets. A useful first contribution is to [review your device's capabilities](DEVICES.md) and report which readings Android actually exposes. Every carrier and device family helps.

Fork the project and open a pull request against `main`. Read the [contribution guide](CONTRIBUTING.md), [community guidelines](CODE_OF_CONDUCT.md) and [security policy](SECURITY.md). Never share subscriber identifiers or private network details.

## Choose your starting point

| If you want to… | Start here |
| --- | --- |
| Diagnose a slowdown | [Network Doctor](DOCTOR.md) and [radio interpretation](RADIO.md) |
| Compare rooms or Wi-Fi channels | [Indoor surveys](SURVEYS.md) |
| Build with the data | [Local API](DEVELOPER.md) and [desktop setup](desktop/README.md) |
| Test experimental features | [Advanced Lab](ADVANCED.md) |
| Check what has been tested | [Release notes and known limitations](RELEASE.md) |

## Project status

Android 10+ · Standard and Advanced editions · 1.0.0-rc01. Apache License 2.0. Working name and application ID pending availability and trademark review.

## Try it

Use JDK 21 with Android SDK platform 36 and build tools 35.0.0. Set ANDROID_HOME or use Android Studio. From the repository root run

```powershell
.\gradlew.bat :core:test :radio:assembleDebug :app:assembleDebug
adb install -r app/build/outputs/apk/standard/debug/app-standard-debug.apk
adb install -r app/build/outputs/apk/advanced/debug/app-advanced-debug.apk
```

Install either or both debug APKs. Standard retains org.signalpilot. Advanced uses org.signalpilot.advanced with separate data, permissions and an **Advanced Lab**. Only one edition can serve the local API on port 8765 at a time. See the [experiment guide](ADVANCED.md) and [competitive analysis](COMPETITIVE_ANALYSIS.md).

On Linux and macOS use `bash gradlew`. The first build downloads Gradle and dependencies.

1. **Home** samples Android's cached observations every two seconds while visible (six seconds in Battery Saver). The chart retains up to 30 samples. Tap **Diagnose My Internet** for live advice, recent changes and [Network Doctor 2.0](DOCTOR.md). After an opt-in test, choose Everyday, Gaming or Video calls to see the measured score, supporting evidence and suggestions. Compare uses the two most recent completed tests in this session.
2. **Map** supports [custom grids, saved surveys, comparison, router trials and PNG export](SURVEYS.md). Open Radio for the optional Wi-Fi channel analyzer.
3. **Radio** shows the reported active data SIM's (or default SIM's) LTE and NR measurements when available, plus active Wi-Fi RSSI. Devices can hide metrics or return old readings. LTE and NR can appear together. The **5G mode & aggregation** card separates Android’s data type, display indicator and serving bandwidths. On Android 11+ grant optional Phone access under SIMs and use mobile data for the clearest results. See the [interpretation guide](RADIO.md).

4. **Test** runs only when you tap Run internet test on a validated connection. Keep the tab visible. Cancel stops further probes and transfer loops as soon as any blocking network call returns. Changing the default network invalidates the run. With SIM access enabled, the latest matched mobile test for each SIM also appears in SIMs for this session.

5. **SIMs** requests optional Phone permission only on tap. It lists Android-visible active subscriptions by logical slot and operator. Default data is the user's preference. Active data is the Android-reported mobile data subscription, which can be different even while Wi-Fi carries traffic. Inactive eSIM profiles and restricted subscriptions may be hidden.

6. **Dev** enables optional Developer Mode for this app session. The Live view shows signal data, Events explains route and validation changes, and History compares completed speed tests. [API and export guide](DEVELOPER.md).

7. **Devices** in the header opens this handset’s compatibility report and the searchable offline catalog. Inspect the JSON before saving or import another report locally. See the [community device guide](DEVICES.md) for the evidence labels, sources and pull request workflow.

## Comparing operators

Enable both SIMs. In the same spot, turn off Wi-Fi and VPN, select a data SIM in Android settings and wait for Test to show the expected SIM. Run the test and repeat with the other SIM. Review timestamps, rates and delay in SIMs. Clear results before changing location. SignalPilot never switches SIMs or changes network settings.

- Live comparison requires valid RSRP on the same technology across all visible SIMs. A lead below 5 dB is treated as close. Signal alone cannot predict speed.
- Mobile tests are associated only on Android 11+ with one known active subscription. The app rechecks the route and active data ID during probes and between stages. Wi-Fi, VPN, ambiguous and Android 10 tests remain unassigned. A switch between checks may go undetected.
- Only comparable measurements are ranked. Delay requires matching probe protocols. The top two results within 5% are treated as close. A single short test is a snapshot. Repeat before deciding on a carrier.
- The SDK exposes NetworkMonitor.subscriptions() and compareSims(). Hosts opting in must declare READ_PHONE_STATE and obtain runtime permission. No comparison permission is required to use sample().

## Understanding test results

- One Android DNS lookup for speed.cloudflare.com includes any resolver caching. The app uses the active network and never overrides DNS.
- Eight IPv4 ICMP echo requests use a one-second reply window and a 300 ms pause between probes. Packet loss is the fraction of missed replies, with 12.5 percentage point resolution. Filtering or rate limits can affect results. When no echoes return or ping sockets are unavailable, eight TCP connects to port 443 replace echo timing and packet loss stays blank.
- Latency is the median successful round trip. Jitter is the mean absolute difference between consecutive successful samples. Gaps are skipped. Any missed probe flags instability, followed by jitter of at least 20 ms or median delay of at least 120 ms. These thresholds describe only this short sample.
- Cloudflare HTTPS transfers use a 2 MB GET and 0.5 MB synthetic POST plus protocol overhead. Rates are decimal Mbps including setup and server response time. Short samples can underestimate peak speeds. Failed or partial transfers show a dash. Test results feed a separate Doctor assessment. The offline score remains independent.

## SDK

Use `implementation project(':radio')` in an Android module in this build. It exposes the pure Kotlin `:core` dependency. Standalone AAR consumers also need the core JAR.

```kotlin
import org.signalpilot.core.diagnose
import org.signalpilot.radio.NetworkMonitor

// Worker thread
val sample = NetworkMonitor(context).sample()
val report = diagnose(sample)
```

The offline signal heuristic assigns 0 for no active route. Unknown, captive, unvalidated and signal-less routes have no numeric score. For validated Wi-Fi use RSSI. For validated mobile data use RSRP for the reported LTE or NR data type. If no type is available, use the first valid LTE/NR reading. A known type without a matching measurement leaves the score blank. VPN and Ethernet never inherit cellular readings.

| Estimate | Wi-Fi dBm | Cellular dBm |
| --- | --- | --- |
| 95 | ≥ −60 | ≥ −90 |
| 75 | −75 to below −60 | −110 to below −90 |
| 45 | below −75 | below −110 |

Subtract 25 once for reported RSRQ below −15 dB or reported signal-to-noise ratio below 5 dB. Missing quality incurs no penalty. These are preliminary rules. The score cannot measure speed, packet loss or congestion.

## Privacy and contributions

The app requests INTERNET for the opt-in test and optional loopback server and reads network and Wi-Fi state. Cloudflare receives the connection IP and normal request metadata during tests. The Cloudflare test sends no radio measurements or device identifiers. Authenticated local API clients and user-selected exports can receive radio measurements. Optional precise location access is requested only for reading cached Wi-Fi channels. The app never asks for GPS coordinates. With optional READ_PHONE_STATE granted, the foreground monitor reads subscription handles, slot numbers, carrier names and radio data locally. Results are keyed by subscription, slot and operator in memory. Unlisted SIM results are discarded on refresh. Revoke access in Android app settings. Android supplies its own internet validation status. No account, ads, background analytics, IMEI or IMSI. Only Developer Mode stores test history on disk. Compatibility imports stay in memory. Exported device files include manufacturer, model, Android major, API level and capability states. Turn it on and choose Clear logs and history to delete saved tests. Saved maps stay in private storage until deleted. Unsaved map edits disappear after the session.

For device reports include model, Android version, available metric names and reproduction steps. Omit identifiers, network names, addresses and precise locations. Add tests to core for scoring changes. Before release verify on real LTE, NR, dual SIM and Wi-Fi devices, including network changes, airplane mode, restricted metrics and rotation.

## Roadmap

- v0.1–0.3 initial monitoring, Compose dashboard and local doctor implemented.
- v0.4 manual coverage grid, extended in v0.12.
- v0.5 opt-in speed and stability checks implemented. Optional local history is available in Developer Mode.
- v0.6 live SIM comparison and session mobile test matching implemented. Physical dual-SIM validation pending.
- v0.7 Android developer dashboard, local API, stream, events, exports and opt-in Room test history.
- v0.8 offline device catalog, feature observations, report preview, import, export and contribution validation.
- v0.9 separate editions, foreground experiments, configurable rules, radio diagnostics and Android settings navigation. Privileged modem writes remain deferred.
- v0.10 5G mode evidence, LTE carrier aggregation indicators, serving bandwidths and developer events.
- v0.11 Network Doctor 2.0 with profile scoring, confidence labels, recent stability and before/after comparison.
- v0.12 editable floor grids, potential dead zones, placement trials, saved comparison and PNG export.
- v0.13 opt-in Wi-Fi channel overlap analysis.
- v0.14 [React desktop dashboard and local self-hosting](desktop/README.md).
- v0.15 Battery Saver sampling and physical device smoke tests.
- v1.0 release candidate. See [verification and release status](RELEASE.md).
