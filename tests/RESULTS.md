# 4.0 release validation

## Build and release identity

- OpenJDK 21; Google Android SDK Platform 35 (revision 2) and Build Tools 35.0.0.
  Both downloaded archives matched the SHA-1 values in Google's official SDK repository XML.
- `python3 build.py` completed Java 11 compilation, resource linking, D8, alignment and APK signing.
- Actual APK: 111,124 bytes. SHA-256:
  `0d75b5efaae05a1c6b4cf775cc8ea34b803c1eccbba3f14950e671a22b46ef50`.
- Verified using Android Build Tools: package `cn.local.stackassist4`, versionCode 9,
  versionName 4.0.0, minSdk 30, targetSdk 35, launcher, no INTERNET permission,
  no debuggable flag, zipalign, v2/v3 signatures. Public certificate SHA-256:
  `bb5726b078d74e1d8fd08b6853e2aca6146c047c7cdea69ac455b73b52ac23d6`.
- This is a newly signed package, not an in-place upgrade from previous versions.

## JVM regression suite

`python3 tests/run.py` exited 0:
- 25 new assertions: one-to-one board and move checks, interrupted route validation,
  descriptor bounds and null rejection, invalid recognition groups and blockers,
  exact tray multiplicity, changed tool mask retry guard, and screenshot throttling.
- 16,728 core checks, 2,011 speed/cache checks, 148 multi-touch checks,
  604 route checks, 12,758 deep planning/cadence checks.
- 6,000 randomized legal-position checks and all 64 delivery patterns are included.
- Three synthetic stack configurations and 1,000 seeds each ran in the existing historical
  strategy harness. These are not real-game clear rates and not a 3.5 vs 4.0 device comparison.

## Independent paired QA (synthetic data)

The same seed corpus was run against original 3.5 and release 4.0:

| Check | 3.5 | 4.0 |
|---|---:|---:|
| Existing JVM checks | 32,249 | 32,249 |
| New JVM regression checks | — | 25 |
| Toolbar recognition: 8 states × 2 skins × 5 stages × 4 dim ratios × 3 gains | 960/960 | 960/960 |
| Cross-theme result receipt | 80/80 | 80/80 |
| Occluded toolbar safely rejected | 240/240 | 240/240 |
| Layered modeled boards cleared | 539/2,700 | 539/2,700 |
| Clear regressions or gains on paired boards | — | 0 / 0 |
| Rack overflow | 0 | 0 |
| Idealized static 54-card rounds cleared | 48/48 | 48/48 |
| Duplicate one-to-one board continuity | Fail | Pass |
| Missing duplicate during single move | Fail | Pass |
| Core refuses retry with changed tool mask | Fail | Pass |
| Accepted prefix after interrupted series | Pass | Pass |

All paired planner outcome, move count, available batch and peak rack measures were
identical. The 48 virtual timing traces were also identical. The default policy remains
conservative and no full-round speed gain or clear-rate gain is established.

Three alternating cloud-JVM runs measured 120 reads per fixture state after a 30-read
warmup. Median of run means (milliseconds):

| Fixture | 3.5.0 | 4.0 candidate |
|---|---:|---:|
| Simple repeated | 3.520 | 2.919 |
| Simple changing | 4.537 | 4.118 |
| Dense repeated | 5.766 | 5.461 |
| Dense changing | 9.863 | 9.718 |

Cloud load varied and some individual measurements regressed. This is a limited
host microbenchmark (no GPU, Android UI, game animation or touch transport), not
a statistically robust claim of device speed. The final exact-source rerun reconfirmed
all correctness/paired outcomes; its timing likewise varied.

Reproduce with generated geometric shapes, no original game screenshot:

```bash
python3 tests/run.py --independent
python3 tests/run.py --independent edge
python3 tests/run.py --independent bench 300 > planner.csv
python3 tests/run.py --independent round > cadence.csv
python3 tests/run.py --independent perf
```

## Android service simulation

The optional Robolectric Android 15 suite was run against the built APK and classes
using Robolectric 4.14.1 and its dependencies. JUnit registered 39 tests, 37 executed
successfully and two screenshot-dependent tests were skipped by their assumptions
(no original user screenshots supplied). The final run completed in 26.812 seconds.
Coverage includes window interruptions, used-item mask transitions, gesture sequences,
late callbacks, capture-generation invalidation, and the bounded verification deadline.
This is Android service simulation, not an actual handset or WeChat game test.

## Limitations

The separate synthetic device fixture and fixture-only assistant APKs also compiled with independent
ephemeral signing keys; neither was installed or operated on a device. The fixture assistant package
is distinct from the production package.

No real Android handset or WeChat round was available. Do not claim a game clear rate,
physical-device compatibility, native multitouch throughput, or measured total-round speed
based on JVM simulation. The optional Android simulator suite requires its own dependencies.
Use docs/device-acceptance.md for the physical acceptance procedure.
