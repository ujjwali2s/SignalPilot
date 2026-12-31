# Community device compatibility

## Check a phone

Open **Devices** in the header. SignalPilot checks Android feature declarations, available modem information and valid LTE, NR and Wi-Fi readings. It accumulates positive observations in memory for the session. Viewing the catalog and generating a report need no new permission. Existing optional SIM access can provide additional observations. No speed test runs.

| Evidence | Meaning |
| --- | --- |
| Android | Android declared a feature or reported it through a modem API. Dual SIM here means support for at least two logical modems. |
| Observed | A valid measurement was exposed, or two distinct SIM slots were visible during this session. |
| Unknown | No conclusive evidence. A hidden or missing measurement stays unknown. |
| Listed | A manufacturer source lists this capability for the indicated variant. |
| Unsupported | A manufacturer specification rules out this capability for the variant. |

A cached 5G observation cannot prove attachment, SA or NSA. LTE RSSNR and NR SS-SINR are separate. Modem declarations can be restricted. Model codes and marketing names can differ. Check the region and variant before relying on a manufacturer listing. Exact model matches use both manufacturer and model, ignoring case. Catalog entries never upgrade local readings.

## Share a report

1. Check **This device** after using the phone under normal conditions. Tap **Review report** and read the exact JSON. **Save JSON** opens the Android document picker. Choose a trusted location. The app does not upload files.
2. The file contains schema version, manufacturer, model, Android major version (nullable), API level and feature states. No operator, network IDs, serial number, timestamp, raw measurements, location or account is included. Rare device combinations and custom ROM labels can still identify a device. Check labels before sharing. A public pull request also reveals your hosting account.
3. To inspect another report privately, choose **Catalog → Import report**. Imports are unverified, limited to the latest 30 distinct reports and discarded when the session ends. **Clear imports** removes them immediately. Use **View details** to see limitations and evidence. Search by brand, model, region, Android major or API level. Chips filter for positive feature evidence.
4. To contribute to a checkout, create `devices/reports/` if needed. Put a reviewed handset export there using a lowercase model-based filename such as `brand-model-api36.json`. Avoid serial numbers and personal names. Do not publish emulator outputs as handset observations.
5. Run the checks below. Submit a pull request with the report and a short description of the test circumstances. Do not attach unrelated logs, SIM details or screenshots containing personal information. Accepted reports enter the next packaged catalog. There is no automatic sync.

```sh
python tools/check_devices.py path/to/SignalPilot-device.json
python tools/check_devices.py
python -m unittest discover -s tools -p 'test_devices.py'
```

## Review criteria

Use Python 3.10+. The checker accepts schema version 1, UTF-8 JSON up to 8192 bytes per observation and the exact feature set from `Capability`. Missing measurements use UNKNOWN. SA, NSA and band selection must stay UNKNOWN in observations. Metrics allow OBSERVED or UNKNOWN. Hardware declarations can use DECLARED. eSIM allows DECLARED or UNKNOWN. Extra fields, conflicting radio observations and duplicate JSON keys are rejected.

The checker verifies structure. Maintainers must also review device labels for identifiers, verify the model and OS combination, reject fabricated or emulator observations and check conflicting evidence. Keep distinct observations separate. Never treat a missing observation as proof that a feature is unavailable.

## Manufacturer references

The initial catalog contains seven published hardware specifications and no claimed community handset observations. To propose a reference, edit [specifications.json](devices/specifications.json) with region, manufacturer link and only explicitly documented capabilities. Do not infer exposed signal metrics from hardware specifications.

| Models | Manufacturer reference |
| --- | --- |
| Pixel 9 and Pixel 9 Pro XL | [Google Pixel hardware specifications](https://support.google.com/pixelphone/answer/7158570?hl=en) |
| OnePlus 12, 13 and 13R | [OnePlus 12 India](https://www.oneplus.com/in/12/specs), [OnePlus 13 India](https://www.oneplus.com/in/13/specs), [OnePlus 13R India](https://www.oneplus.com/in/13r/specs) |
| Redmi Note 13 5G and Redmi 13C | [Xiaomi India Note 13 5G](https://www.mi.com/in/product/redmi-note-13-5g/specs/) and [Redmi 13C](https://www.mi.com/in/product/redmi-13c/specs/) |

## SDK

Call `org.signalpilot.radio.deviceProfile(context)` off the UI thread. Update the returned immutable profile using `profile.observe(snapshot, simState.lines)`. Use `evidence(feature)`, `matches(query, required)` and `limitations()` in your client. The Android app bundles the catalog assets and manages document access. SDK consumers supply their own storage.
