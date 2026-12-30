# Device acceptance (Android 11+; not completed by cloud-only testing)

1. Verify v2/v3 signature and release SHA-256 on the APK. Install 4.0 as a separate
   app, leave the prior app available for rollback but turn its accessibility service off.
   Do not accept unknown installer identity warnings blindly.
2. Launch 4.0. Check accessibility state follows Android settings changes without restarting
   the app. Grant the service only when comfortable with its screen/gesture capabilities.
3. Use the synthetic test fixture or a permitted local test flow. Start automatic mode once.
   The correct board must be observed twice and the first move confirmed.
4. Cover the board with a notification and then adjust volume, once during a sequence and
   once during verification. No new tap should fire when covered. Within 45 seconds and
   only when the same window returns, a pair of fresh frames and a confirmed single move must
   precede further batching.
5. Switch away to a different app or lock the screen. Automation must stop and stay stopped
   after returning. Turn off the service when finished.
6. In a permitted fixture, test all eight bright/used combinations of the three tool icons.
   When a state changes, no old coordinate may be retried; the full toolbar and current board
   must be recognized again. Verify the removed cards can be re-centered safely.
7. Repeat comparable boards on both versions on the same device, with the same background and
   item-state conditions. Record total elapsed time, confirmed taps, missed inputs, wrong
   selections, manual interventions, and clear/stopped outcome. Do not confuse gestures
   dispatched with successful gameplay.
8. For a fault, capture the smallest non-sensitive demonstration or reproduce using synthetic
   fixture data. Do not upload account messages, credentials, screenshots with personal
   content, or game assets to the public repository.

No real handset/WeChat gameplay or vendor identity attestation was performed by the cloud build.
