# StackAssist 4.1 independent regression QA

Test scope: Java engine/recognition checks, synthetic Android 15 (API 35) window events, launch intents and gesture callbacks through Robolectric 4.14.1, and cryptographic APK confirmation. These host tests are **not** a physical-device WeChat / Douyin play-through. In particular, platform-specific real-world recognition and OEM accessibility windows must be validated on actual devices.

- The original 10-test baseline against 4.0 reproduced three regressions: helper overlay falsely blocked second tap; repeated unrelated events starved recovery; prior game marker was lost when helper was opened. Seven controls passed. See `baseline-regression.log`.
- The first 4.1 candidate passed 26 independent window/launch methods. The 39-method inherited suite initially showed one diagnostic labels mismatch when generic visual proof timed out with missing controls; the test caught no unsafe tap. Later candidate addressed this and added tighter host selection and bounded visual proof tests.
- Pure Java `tests/run.py`: 32,274 explicit assertions passed, plus 3,000 strategy trials. Independent fixture run: all 960/960 synthetic toolbar states (all eight masks), 80/80 theme-switch and 240/240 obscured-tool rejection checks passed. The engine was unchanged by window hotfix.
- No user screenshots, private game imagery, screen capture buffers, signing keys, or device logs are included here. This package contains only synthetic test source, build-verification data and sanitized results.

To reproduce independent synthetic host checks, build project and run:

```
python3 run_window.py BUILT_PROJECT DIRECTORY_OF_TEST_JARS
```

Use Android 15 android-all and Robolectric test dependencies as specified in the project's `tests/android` documentation. The integrated project test runner also includes these cases. Optional legacy screenshot-dependent smoke tests use assumptions and are skipped when no authorized fixture is supplied.

## Final artifact

- APK SHA-256: `2e26f9e66901ea2cec5fffeef6bb750d6a2fccd9e40ef12286e0d1115e124ecb`
- Application ID: `cn.local.stackassist4`; versionName `4.1.0`; versionCode `10`; minimum SDK 30, target SDK 35.
- Same signer as 4.0: `bb5726b078d74e1d8fd08b6853e2aca6146c047c7cdea69ac455b73b52ac23d6`; APK v2/v3 digests and signature cryptographically verified, official apksigner and zipalign also passed. No requested Android permissions in manifest; the accessibility service still requires Android's system permission and explicit user enablement.
- All nine pure engine source files byte-identical to the previously tested 4.0 engine. The hotfix changes Android host logic, UI and metadata rather than tile vision/planning.
- Final Android 15 host suite: JUnit 69 methods, 67 executed successfully and 2 optional screenshot-fixture assumptions skipped, 0 failures. Includes 30 independent cases: own/foreign/unknown overlay classification, notification and volume, stale and repeated event recovery, locked/sensitive/non-game and cross-host refusal, warm handoff, both host launch actions, selected-host manual path, proof request budgets and no unauthorized simulated taps.
- The final toolbar-state regression uses a named live-game window fixture (all original transition assertions retained); the independent generic-window tests separately exercise the tighter four-request validation budget. Capture retries count against that budget.
