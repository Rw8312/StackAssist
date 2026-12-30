# Changelog

## v4.1.0 — Window handoff and recovery hotfix

- Avoid false cover pauses caused by proven own-overlay bounds or narrow nonfocused system edge handles, retaining strict target overlap checks.
- Deduplicate stale window-state notifications without weakening actual overlay, focus, lock and app-switch guards.
- Preserve existing mini-game structural identity when the helper opens, return to prior task, use a short explicit visual proof for unknown roots.
- Add experimental explicit Douyin host support and sanitized pause diagnostics. No real Douyin/phone compatibility result claimed.
- Same application ID and certificate as 4.0; versionCode increments to 10.


## v4.0.0 — Reliability and release engineering

Implemented 17 items covering cache and matching, bounded planning, capture and gesture lifecycle, theme and tool-state verification, UI, reproducibility and signing. See README for the enumerated changes and tests/RESULTS-4.0.md for measured limitations. Independent QA and Android host simulation completed; physical device validation remains open.

## Restored history

- v3.5 — eight used-tool combinations; invalidate stale plans; signer checks.
- v3.4 — system overlay interruption recovery and spent-tool recognition; separate signer/package.
- v3.3 — one automatic mode; deep planning up to twelve groups, conservative six-gesture sequence.
- v3.2 — sequence planning and grouped gestures.
- v3.1 — multi-touch experiments and color normalization, with single-input fallback.
- v3.0 — speed/cadence strategy and simulation.
- v2.0 — automatic mode and underlay prediction.
- v1.0 — offline board recognition and seven-slot planning.

Historical tags and assets are reconstructed from the actual archived delivery files; the import commit dates are current. Their original SHA-256 hashes and app/certificate identity are recorded in docs/PROVENANCE.md. The MIT license applies to the project source; third-party names do not imply endorsement.
