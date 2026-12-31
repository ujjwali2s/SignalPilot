# SignalPilot 1.0.0-rc01

Android 10+ · version code 9 · release candidate

## Try the build

Install SignalPilot-Standard.apk for everyday use. SignalPilot-Advanced.apk adds Lab and uses separate local storage. Both are debug-signed for testing. A conflicting installation signed by a different key will block updates. Back up any wanted data before changing keys. The two unsigned AABs are inputs to a future signing process. Keep testing builds and production signing keys separate.

- [Surveys and channel analysis](SURVEYS.md)
- [Network Doctor](DOCTOR.md)
- [Developer Mode and local API](DEVELOPER.md)
- [Desktop and self-hosting](desktop/README.md)
- [Advanced Lab](ADVANCED.md)
- [Device compatibility](DEVICES.md)

Open the web dashboard by extracting SignalPilot-Desktop-Web.zip, running `python serve.py` in that folder and visiting http://127.0.0.1:8865/. JSON import works without a phone. Live mode requires a trusted USB bridge and a foreground SignalPilot API session.

## Reproduce the Android checks

Use JDK 21, Android SDK 36 and one authorized USB test device. The test runner starts the app, writes a temporary survey, verifies image decoding, waits for live samples, starts a loopback API session, checks authenticated and anonymous responses and closes the activity. It does not change radio settings or grant permissions.

```powershell
.\gradlew.bat :core:test :app:assembleDebug :radio:assembleRelease :app:bundleRelease :app:lintStandardDebug :app:lintAdvancedDebug :app:assembleStandardDebugAndroidTest :app:assembleAdvancedDebugAndroidTest
adb -d install -r app/build/outputs/apk/standard/debug/app-standard-debug.apk
adb -d install -r app/build/outputs/apk/androidTest/standard/debug/app-standard-debug-androidTest.apk
adb -d shell am instrument -w org.signalpilot.test/org.signalpilot.DeviceSmoke
adb -d install -r app/build/outputs/apk/advanced/debug/app-advanced-debug.apk
adb -d install -r app/build/outputs/apk/androidTest/advanced/debug/app-advanced-debug-androidTest.apk
adb -d shell am instrument -w org.signalpilot.advanced.test/org.signalpilot.DeviceSmoke
python -B tools/check_devices.py
python -B -m unittest discover -s tools -p test_devices.py
```

Run the desktop build described in desktop/README.md before `python -B tools/package_candidate.py`. Verify SHA256SUMS.txt after transferring artifacts. Rebuilding with a different debug certificate changes the APK hashes.

## Local test results

- 53 Kotlin tests, four device catalog checks and three dashboard server tests passed. The catalog validator accepted seven specifications. No user observations were submitted.
- Both Android flavors built. Android lint reported zero errors, 11 Standard warnings and 12 Advanced warnings. APK Signature Scheme v2 verified for both debug builds.
- Standard passed the USB instrumentation run. Advanced timed out once waiting for foreground samples. With its activity confirmed in front, two consecutive runs passed. The cause of the first timeout remains unconfirmed.
- Map serialization, PNG decoding, live updates, authentication and shutdown ran on the handset. The temporary instrumentation packages were removed afterward. A single 5G measurement was saved in a test survey. Full indoor validation is pending.
- Browser JSON import, chart rendering, simulated live polling and disconnect passed in Edge.
- The Windows x64 Tauri executable launched, rendered the chart and authenticated against a local simulated phone API. Extract SignalPilot-Windows.zip completely and keep WebView2Loader.dll beside the EXE. The Windows executable is unsigned. The local GNU toolchain required LLVM dlltool, windres and rust-lld for the Tauri build script and executable.

## Validation boundaries

Physical testing covers one Android 16 handset. Live cellular signal and a saved manual 5G spot were observed on Standard. The automated PNG check uses a synthetic floor and an in-memory stream. It does not test every Android document provider. The browser test used a local JSON fixture and simulated live responses. Optional location and phone access were not granted by automation.

Before public distribution, validate on more devices, including Android 10, verify a dual-SIM swap, real Wi-Fi scan results, the complete desktop USB flow, battery drain over longer sessions, indoor retests and transfer performance. Review the name, application IDs, privacy disclosures, third-party notices, production signing and store declarations. Privileged modem writes are outside this candidate. There is no automatic uploading, root access or publication.
