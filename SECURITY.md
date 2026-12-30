# Security and responsible use

StackAssist is an offline Android accessibility research project. A user must explicitly
enable its accessibility service before interaction. The shipping manifest has no
internet permission. Screen pixels are processed in memory and are not saved by the app.
Do not enable automation on sensitive screens or in apps/games where automation is not allowed.
Do not operate advertisements, purchases, private messages, sharing or account controls.

This release has not undergone an app-store, vendor or third-party penetration assessment.
APK signing proves publisher consistency, not safety certification. Compare the published
certificate fingerprint and SHA-256 and review the source before installing. Only enable one
StackAssist version's accessibility service. Disable the service when finished.

Never commit or attach signing private keys, passwords, personal screenshots or game artwork.
Use synthetic test inputs for reproducible reports. If you discover incorrect gesture
targeting or a sensitive-screen exposure, disable the accessibility service and report
a minimal reproduction with synthetic/redacted data through GitHub's private vulnerability
reporting if available. Otherwise avoid posting confidential details in public issues.
