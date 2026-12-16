# Lessons from real TVs

One line per thing that failed on a real TV, so the next session knows.

- 2026-12-14, LG webOS 4.1 (after 2026 firmware): pairing fails at once with "403 pairing rejected: blacklisted certificate detected". LG now blocks the public Connect SDK test certificate (`com.lge.test`). Fix: on that error, register again with an unsigned manifest (no `signed` / `signatures`). Tested 2026-12-15 on the laptop: pairs, saved key reconnects silently, volume / system info / pointer socket / media all ok. The TV rejects the signed manifest even with a saved key, so always fall back.
- 2026-12-15, same LG: port 3000 is open but refuses WebSockets; only wss on 3001 works.
- 2026-12-16 Release build crashed on start (IllegalAccessError: kotlin.sequences class inaccessible) because the template's R8 `packageScope` (only androidx/kotlin/kotlinx) shrank part of the app. Fixed by removing packageScope. Always run the release build on the phone before uploading.
