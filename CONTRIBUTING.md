# Contributing to SignalPilot

You can help with a phone, a reproducible bug, clearer instructions or a patch. The project accepts contributions through public forks and pull requests. No repository access request is needed.

## Pick a first contribution

- **Have an Android phone?** Follow the [device report guide](DEVICES.md). Review the JSON before sharing. A public pull request associates the report with your GitHub account.
- **New to Kotlin?** Look at the [good first issues](https://github.com/ujjwali2s/SignalPilot/issues?q=is%3Aissue%20is%3Aopen%20label%3A%22good%20first%20issue%22). The pure Kotlin module runs without a phone.
- **Testing the app?** Tell us which edition and Android version you used, the steps, expected result and actual result. Use the [issue forms](https://github.com/ujjwali2s/SignalPilot/issues/new/choose).
- **Proposing a new algorithm or permission?** Start a [discussion](https://github.com/ujjwali2s/SignalPilot/discussions) about evidence, failure cases and privacy before making a large change.

Comment on an existing issue if you want to work on it. Small fixes can go directly to a pull request. Use the [private security channel](SECURITY.md) for vulnerabilities.

## Fork and build

Fork the repository on GitHub, then replace YOUR-USERNAME below.

```sh
git clone https://github.com/YOUR-USERNAME/SignalPilot.git
cd SignalPilot
git remote add upstream https://github.com/ujjwali2s/SignalPilot.git
git switch -c fix/short-description
```

Use JDK 21, Android SDK platform 36 and build tools 35.0.0 for Android. Set ANDROID_HOME or configure Android Studio. Use the checked-in wrapper. On Windows replace `./gradlew` with `.\gradlew.bat`.

| Area | Where to work | Checks |
| --- | --- | --- |
| Scoring, radio evidence, heatmaps | core | `./gradlew :core:test` |
| Android observations | radio | `./gradlew :radio:assembleDebug` |
| Compose app and Lab | app | `./gradlew :app:assembleDebug :app:lintStandardDebug :app:lintAdvancedDebug` |
| Catalog | devices, tools | `python tools/check_devices.py` and `python -B -m unittest discover -s tools -p test_devices.py` |
| Desktop | desktop | In desktop run `npm ci`, `npm run build` and `python -B -m unittest discover`. See [desktop setup](desktop/README.md). |

Use Python 3.10+ and Node 24. For physical Android checks see [the device test commands](RELEASE.md). Only use your own device or one you have permission to test. The speed test uses mobile data when on cellular.

## Before opening a pull request

1. Keep the change focused. Add a regression test for behavior changes. Explain missing readings and avoid inferring capabilities from an unavailable value.
2. Preserve offline use, optional permissions and local processing. Use synthetic fixtures. Remove phone numbers, subscriber identifiers, cell IDs, tokens, network names, addresses, exact locations and private paths from screenshots and logs. Never upload signing material.
3. Run the relevant checks and record what you tested. Mark emulator results separately. Documentation-only changes can use a link check and a preview.
4. Commit and push your topic branch, then open a pull request against `ujjwali2s/SignalPilot:main`. Link the issue with `Fixes #123` if it resolves it.

A maintainer reviews external workflow runs before they start. Keep your branch up to date with main. Android, Desktop and Device catalog must pass, and review conversations must be resolved before squash merge. You can update an existing pull request by pushing to its branch.

By contributing you agree to the [Code of Conduct](CODE_OF_CONDUCT.md) and submit your contributions under the [Apache License 2.0](LICENSE). Only contribute work you have the right to share. Disclose third-party sources and licensing.
