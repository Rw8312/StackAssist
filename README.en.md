# Yang Le Ge Yang Auto-Clear Plugin · StackAssist

[简体中文](README.md) · [English](README.en.md) · [Download releases](https://github.com/wolsoug-ai/StackAssist/releases)

**StackAssist** is an independent, open-source Android tile-matching and accessibility assistant designed for 羊了个羊 (Yang Le Ge Yang). Its goal is to automatically recognize the board, plan safe triples and minimize intervention from the beginning of a round through completion. It uses offline image processing and bounded search, not a remote service. It is not affiliated with the game or its publishers. It cannot guarantee a win.

## Highlights

- Offline visual recognition of visible tiles, the seven-slot rack, and partially exposed tiles; no network permission.
- A single automatic policy with up to 12 groups of look-ahead; bounded visible-tile sequences and receipt verification.
- A three-item state detector covering all eight combinations of consumed/available tools; tools themselves are not clicked automatically.
- Window-aware interruption handling: user reports from 4.0 motivated fixes for false pauses after the first move, helper overlay geometry, noisy window events, and fresh-frame recovery.
- Start from an already-open game, or explicitly launch WeChat or Douyin. Douyin host support is experimental: real Douyin board geometry and behavior have not yet been verified on a phone.
- Stop on lock, unsupported app, sensitive screens, or an unverified game board. No advertising, payment, sharing or tool buttons are deliberately clicked.
- Versioned original APKs, source archives, checksums, verified signatures, reproducible tests, and public CI.

## Install and use

1. Download the signed APK from [Releases](https://github.com/wolsoug-ai/StackAssist/releases). Confirm its SHA-256 checksum. Android 11 (API 30) or newer is required.
2. For users of 4.0, check the package and certificate before installing an update. 3.5 and earlier used different signing identities; do not treat them as direct upgrades. Enable only one installed helper's Accessibility Service at a time.
3. Enable StackAssist in Android Accessibility settings if you trust it. An accessibility service can see the screen and send input; revoke it whenever you no longer need it.
4. Already opened the game? Open StackAssist and select **Return to existing round and start automatically** (返回已有对局并自动). It returns to the previous task rather than deliberately launching a new host home page. If needed, navigate back to the open game and use the floating Auto button.
5. Otherwise choose **Start automatically and open WeChat** or **Start automatically and open Douyin**, enter an authorized portrait game, and wait for the verified board. Stop or close the floating panel at any time.
6. The screenshot preview is a separate offline static analysis tool and sends no touch input. If a pause remains, the status message is meant to help diagnose the gate; it is not an instruction to disable protections.

## 4.1 verified results

- Core: 32,274 assertions passed.
- Android API 35 host: 69 methods, 67 executed successfully, two screenshot-dependent cases skipped; no failures. Thirty targeted synthetic handoff tests are included.
- Tile tool states 960/960, theme transitions 80/80, occlusion safety 240/240.
- 4.1 uses the **same** 4.0 package `cn.local.stackassist4` and signing certificate, version code 10. APK v2/v3 signature and alignment were verified.
- This fixes reproduced window and recovery defects in simulation, without claiming a new full-round speed or clear-rate improvement. See [the independent 4.1 report](docs/independent-qa-4.1/README.md).

## Build and verify

Install JDK 17/21, Python 3.9+, Android SDK Platform 35 and Build Tools 35.0.0, set ANDROID_HOME, then run:

```bash
python3 build.py
python3 tests/run.py
python3 tests/run.py --independent
python3 tests/run.py --independent edge
```

See [the test results](tests/RESULTS.md), [device acceptance procedure](docs/device-acceptance.md), [version provenance](docs/PROVENANCE.md), and [independent QA](docs/independent-qa/README.md). GitHub Actions runs the source tests and builds a separately signed test APK. The public source does not include the release private key or password. For an in-place update, the package, signing identity, and increasing version code must match; local self-signing is not app-store or handset-vendor approval.

## Limitations, privacy and responsible use

Host simulation and generated visual fixtures test software logic; they do not prove real WeChat/Douyin throughput, full-round completion or a live platform's compatibility. No private game screenshots or user/corporate data are bundled. The helper does not request INTERNET or intentionally save screenshots. It uses in-memory frames. It cannot guarantee accuracy on completely covered tiles or all device and layout variants. Accessibility actions may interfere with an application, and automation may violate game/platform rules. Use only where you have permission and stop if the screen or intended action is uncertain. Do not use it on payment, account or sensitive pages.

## History and license

[Changelog](CHANGELOG.md) · [Original archived versions](https://github.com/wolsoug-ai/StackAssist/releases) · [License](LICENSE). Historical commits were reconstructed from authentic delivered archive contents; commit timestamps reflect import dates, not fabricated dates. The source is MIT-licensed; third-party names are descriptive and do not imply endorsement.
