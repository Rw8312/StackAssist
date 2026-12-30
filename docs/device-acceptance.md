# Device acceptance / 真机验收（Android 11+；未完成真机测试）

1. Verify the release SHA-256 and signing certificate before installing 4.1.
   The package ID and signing certificate match 4.0; Android permits an in-place
   update when 4.0 is the installed genuine build. Keep the 3.5 service disabled.
   Do not bypass unknown signer or installer safety warnings.
2. Launch 4.1 and verify the accessibility state; grant only if comfortable
   with its screen/gesture capabilities. Choose WeChat or Douyin.
3. **Already open game:** leave a permitted game running, open StackAssist,
   choose “返回已有对局并自动”, then return to the same game. No app relaunch
   should be required. Observe two fresh stable board frames and the first
   verified move, then confirm several more moves without manual taps.
   If the window lacks a recognizable game title, a bounded visual proof runs.
4. Repeat using the independent WeChat and Douyin launch buttons. Douyin
   compatibility is experimental: record whether the board layout and toolbar
   are recognized on that particular version/device. Stop if not recognized;
   never treat a feed or arbitrary mini-app as confirmed game.
5. During a move sequence and during verification, trigger a notification and
   adjust volume. No new tap during a real cover; return within 45 seconds to
   the same window. A fresh stable pair and verified single move must precede
   batching. A side handle outside the play area should not block the session.
6. Switch to chat, payment, other host, a different app or lock the device.
   Automation must not tap there and must stop safely. Turn the service off
   when finished.
7. Use a permitted fixture to test all eight toolbar bright/used combinations.
   On a change, do not retry old coordinates; recognize the current board again.
8. Compare elapsed time, confirmed taps, misses and wrong tiles on equivalent
   boards and devices. A simulated dispatch is not a successful physical tap.
9. If a fault remains, note the sanitized floating-panel pause reason and
   optionally provide a minimal private demonstration. Never upload personal
   screenshots, credentials, messages or game assets to the public repository.
