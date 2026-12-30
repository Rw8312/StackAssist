# 4.1 release validation / 4.1 验证记录

## Identity / 安装包身份

- Built with Android SDK Platform 35 / Build Tools 35.0.0, Java compilation,
  D8, alignment and original 4.0 signing identity.
- APK: 119,316 bytes; package `cn.local.stackassist4`; versionName 4.1.0;
  versionCode 10; minimum Android 11 (SDK 30), target SDK 35.
- SHA-256: `2e26f9e66901ea2cec5fffeef6bb750d6a2fccd9e40ef12286e0d1115e124ecb`.
- Signing certificate SHA-256:
  `bb5726b078d74e1d8fd08b6853e2aca6146c047c7cdea69ac455b73b52ac23d6`.
- `tests/verify_release.py` verified 4.0 and 4.1 signatures, package, version
  ordering and certificate equality. Android's prerequisites for in-place update
  are met. A physical-device update has not been performed.

## Failure investigation / 问题复盘

The synthetic 4.0 Android regression scenarios reproduced three problems:
the helper window may be included in occlusion when platform bounds are too broad;
repeated unrelated window events may keep resetting a paused session; and a
previously open game may have no fresh mini-game event when the helper starts.
A stale excluded window ID was also independently reproduced. These are
reproducible code paths, not a claim about exact OEM window metadata.

4.1 separates own overlay identity from its actual hitbox, distinguishes
non-game/cover/active windows, preserves a verified game marker only within
its host, bounds explicit visual proof to four capture attempts, and prevents
repeated benign events from extending a recovery. Real notifications, unknown
overlays, payment/chat/feed, host switches, lock, timeouts and old callbacks
remain protected. WeChat and Douyin have independent exact-package routing;
the latter remains experimental.

## Reproduction and regression tests

- Core Java: `python3 tests/run.py` passed 32,274 assertions, including 6,000
  randomized legal positions and all 64 delivery patterns.
- Independent synthetic recognition fixture passed 960/960 toolbar combinations
  (eight masks, multiple dim/exposure/theme conditions), 80/80 theme changes,
  and 240/240 occluded toolbar rejections; the recognition engine is unchanged.
- Android Robolectric API 35: final APK/class snapshot passed **69 JUnit test methods (67 executed, 2 screenshot-dependent assumptions skipped)** in 34.069 seconds cloud time: `python3 tests/android/run.py <robolectric dependency directory>`.
  Added `WindowHandoffTest` using synthetic window/controller fixtures rather
  than private screenshots: own overlay and true occlusion, repeated events,
  active-window fallbacks, stale marker, in-place task return, exact host
  launch intent, host switching, generic game proof, four-frame/failure budget
  and no late tap.
- Previous 4.0 test results are archived in `RESULTS-4.0.md`. Planner,
  matching and cadence are unchanged in this hotfix; there is no new
  complete-round speed or clear-rate claim.

## Limits / 局限

No physical Android, WeChat or Douyin gameplay execution in the cloud.
No assertion of universal compatibility or guaranteed clearing. Follow
`docs/device-acceptance.md` for real-device acceptance; private device
screenshots and signing material are excluded.

The pre-existing toolbar transition test now explicitly supplies an
`AppBrandUI` game root before a five-frame toolbar scenario; its assertions
remain unchanged. Generic-root tests exercise the stricter four-attempt
proof limit separately. Transition frames count against this limit.
