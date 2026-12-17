# Build plan: TV Remote App

Android first (Kotlin + Jetpack Compose), then iPhone (Swift + SwiftUI). Brands: Samsung, LG, Google TV.
Finish each phase before the next. Every phase ends with something Ahmed can hold and test on a real TV.
Tick a box `[x]` when the step works on a real phone and TV, and commit.

## Decisions log
- 2026-12-14: Native stack: Kotlin + Jetpack Compose for Android, Swift + SwiftUI for iPhone. Android first.
- 2026-12-14: First brands Samsung, LG, Google TV. Roku later. No IR. No servers.
- 2026-12-14: Pricing decided later, after the app is on the store. No ads or payment SDK until then.
- 2026-12-14: Ahmed can test on an LG (webOS) TV. No Samsung TV and no Google TV device yet, so Phase 1 starts with LG.
- 2026-12-14: Android package name: `com.aheggy.tvremote`.
- 2026-12-14: Ahmed asked Claude to build the first version (Phase 1 + saving the TV) without learning-mode pauses.
  Code written and builds; not yet tested on the real LG TV, so its steps stay unticked until they work there.
- 2026-12-14: `TvDriver.connect` returns the updated `SavedTv` (with the new pairing key); drivers have `disconnect()`.
- 2026-12-15: Ahmed: no "type the IP" box on the setup screen, only the found-TVs list. Typing the IP stays as a step in the connection fixer (Phase 5) for networks that block the scan. `TvManager.connectToIp` is kept for it.
- 2026-12-15: Ahmed: build each step fully and explain afterwards (no TODO parts for him to type). Still small steps, explain new terms, and pause for him to run it.
- 2026-12-16: Ahmed: code walkthrough and learning sessions wait until after the Google Play launch. TV tests of the new remote also later.
- 2026-12-16: App name "Steady Remote" (says it connects every time). Web search found no app with that name; not a trademark check.
- 2026-12-17: Ahmed asked for Google TV / Android TV and Samsung now, next to LG, even without those TVs at home
  (test with a Google TV stick or a friend's TV). The existing `TvDriver` is the common controller interface.
  Protobuf: our own small reader/writer (`Proto.kt`) instead of the protobuf library. Studied androidtvremote2
  (Apache-2.0); samsungtvws (LGPL-3.0) for facts only. One versionCode bump (6) for both brands: one release.

## Next session starts here
-1. (2026-12-17) Google TV and Samsung drivers are written but were NEVER COMPILED (the cloud session had no Android SDK).
   First: Ahmed builds in Android Studio (Build → Make Project), runs the unit tests (`gradlew test`), and pastes any
   errors. Then tries a Google TV / Samsung if he can borrow one (see "How to test" in BUILD-STORY.md), and LG again
   to check nothing broke (the scan, the fixer and the TLS helper changed). Then `gradlew bundleRelease` (versionCode 6).
   Notes on how the pairing works: docs/learning/android-tv-pairing.md and samsung-pairing.md.
0. (2026-12-15) SSDP scan + "TVs on your Wi-Fi" list are written and run on the phone (away from the TV).
   First: Ahmed tests at home: "Change TV" → the LG shows in the list → tap → remote works with no new pairing.
   If it works, tick Phase 3 step 1. The "new IP" reconnect (Phase 2 last step) is also written (`findMovedTv`):
   to test it, connect once from the list (saves the unique ID), then change the TV's IP in the router or TV
   settings and reopen the app. It should reconnect with no prompt. If so, tick Phase 2 step 3.
   Connection fixer first version is written (Phase 5 step 2): Wi-Fi/VPN check, scan results, LG tip, type the IP,
   fixed-IP tip. Opens from "Can't find your TV?" and "Help me connect". Tick it once tried with the TV.
   Also written, not yet tried on the TV: saved TVs list (switch, rename, delete; Phase 5 step 1) and
   auto-reconnect (Phase 5 step 3: drop listener + 15 s ping in LgDriver, retries after 1/3/8 s, again when
   Wi-Fi returns or the app reopens). Test: turn the TV off and on, Wi-Fi off and on, with the app open.
   If the LG doesn't answer pings (reconnects every ~15 s in Logcat), remove pingInterval and note it in LESSONS.md.
   Nicer remote written (Phase 5 step 4): round D-pad, big OK, hold-to-repeat arrows and volume, vibration,
   "Type" window (LG insertText). Test typing in a YouTube or LG search box.
   (2026-12-16) Remote final layout (Ahmed's spec), fills the screen: top row Input | TV name + status dot
   (tap = Change TV) | Power (hold 0.5 s, ring fills; quick tap = shake + "HOLD", sends nothing);
   Settings | YouTube | Netflix | Keyboard (no action yet; Type window code kept); CH bar | Back, Home, Mute | VOL bar
   (bars 64 dp wide, height from the space left; middle column 8 dp gaps); D-pad 70% of width, four separate
   arrow buttons (6 dp diagonal gaps, 12 dp dark ring around OK); media row; A-D round color row in the same columns.
   Sizes come from the real screen (`remoteSizes` in RemoteScreen.kt): round keys 12.7% of width, 44-60 dp.
   One icon size (20 dp), one label style (14 sp medium). Equal gaps (SpaceBetween); scrolls only if it can't fit.
   Previews: 360x640, 411x891, 480x1000.
   TV name: the saved name, "My TV" if none. LgDriver now asks the model name again while the name is empty or
   the old stand-in "LG TV". Dark theme.
   Icons are Material Symbols vector files in res/drawable (no icon library). New LG mappings not yet tried on the TV:
   CHANNELUP/DOWN, MENU (Settings), launch com.webos.app.inputpicker (Input), RED..BLUE, media rewind/stop/fastForward,
   launch youtube.leanback.v4 / netflix. Note any that fail in LESSONS.md.
1. Phase 1 works on the LG (2026-12-15), and reopening reconnects with no prompt. Works on Ahmed's Samsung Galaxy phone too.
   (Galaxy: Samsung's Auto Blocker must be off, or USB debugging is greyed out.)
   Next: detect the TV on Wi-Fi (Phase 3 SSDP), then the "TV got a new IP" reconnect (Phase 2, last step), which needs it.
   Resume at Phase 3 step 1 in learning mode: Ahmed adds the `CHANGE_WIFI_MULTICAST_STATE` permission line to
   `AndroidManifest.xml` himself (already explained to him), Claude reviews it. Then `SsdpScanner.kt`, where Ahmed
   writes the function that reads one SSDP reply (IP + unique ID). The LG replies to
   `ST: urn:lge-com:service:webos-second-screen:1` (checked from the Mac, 2026-12-14).
   Failures go in `LESSONS.md` (with Logcat lines from `tag:LgDriver` / `tag:TvManager`, IP hidden), then fix.
2. Tick the Phase 1 and Phase 2 steps that work on the real TV.
3. After the Google Play launch (Ahmed, 2026-12-16): learning mode, walk Ahmed through the code (`LgDriver`, `TvManager`, `SavedTvStore`, `AppScreen`).

## Phase 0: Set up (one session)
- [x] Ask Ahmed which TVs he can test on (brand, model year) and whether he has a Google TV stick/box.
- [x] Create the Android project in `android/`: Kotlin, Jetpack Compose, Material 3, min SDK 26.
      Package name like `com.aheggy.tvremote` (ask Ahmed to confirm the name).
- [x] Add `.gitignore` for Android Studio / Gradle, and a short `README.md`.
- [x] Empty remote screen with the fixed button layout: power, volume up/down, mute, D-pad, OK,
      back, home, play/pause. Buttons only log the key for now.
- [x] Add the `TvDriver` interface, `RemoteKey` enum, `SavedTv` model and a `FakeDriver` that logs.
- **Done when:** the app runs on Ahmed's Android phone and every button logs its key.

## Phase 1: First real brand, typed IP
Start with the brand Ahmed owns. If he owns none of the three, start with Google TV on a low-cost stick.
- [x] Prove the protocol from the laptop first (small script), so we know the TV answers.
      Script ready: `node tools/lg-test.mjs`. Works on Ahmed's LG (2026-12-15) with the unsigned-manifest retry.
- [x] Write that brand's driver (see the protocol table in `CLAUDE.md`).
- [x] Text box to type the TV's IP. Pair (Allow on TV, or code from the TV screen).
- [x] All remote buttons work. Clear message when the TV doesn't answer.
- **Done when:** every button works on the real TV.

## Phase 2: Remember the TV
- [x] Save the TV: name, brand, IP, unique ID, pairing key (encrypted with Android Keystore).
- [x] Open the app → goes straight to the last TV and reconnects with no new pairing.
- [ ] If the last IP fails: rescan, find the TV by its unique ID, update the IP, reconnect silently.
- **Done when:** close the app, reopen it, and the remote works with no setup. Also after the router gives the TV a new IP.

## Phase 3: Find TVs on Wi-Fi
- [ ] SSDP search for Samsung and LG (with `MulticastLock` and `CHANGE_WIFI_MULTICAST_STATE`).
- [ ] mDNS search for Google TV with `NsdManager` (`_androidtvremote2._tcp`). Written 2026-12-17 (`MdnsScanner`), untested.
      Samsung SSDP added too (`urn:samsung.com:device:RemoteControlReceiver:1`, confirmed at :8001/api/v2/).
- [ ] List of found TVs with their names; tap to pair and save. (Typing the IP is not on this screen; it lives in the connection fixer, Phase 5.)
- **Done when:** the TV shows up in the list within a few seconds.

## Phase 4: The other two brands
- [ ] Samsung driver (WSS 8002, token, `KEY_` names, self-signed cert for local IP only). Written 2026-12-17, not compiled.
- [ ] LG driver (WebSocket 3000/3001, client key, pointer socket for arrows and OK).
- [ ] Google TV driver (Remote v2: pair on 6467 with the on-screen code, control on 6466, saved client certificate).
      Written 2026-12-17 (`tv/androidtv/`), not compiled.
      (Skip whichever one was done in Phase 1.)
- [ ] Typing text where the TV supports it. Power on with Wake-on-LAN for Samsung and LG.
      2026-12-17: Keyboard button opens the Type window again (all three brands). Wake-on-LAN written for Samsung
      (saved MAC); LG has no MAC yet.
- **Done when:** each brand Ahmed can test pairs once and works every time the app opens.

## Phase 5: Mixed home + connection fixer + polish
- [ ] Saved TVs list: rename, delete, switch in one tap, remembers the last one. Buttons never move.
- [ ] Connection fixer screen (steps in `CLAUDE.md`): Wi-Fi check, same-network check, brand tips
      (Samsung "Deny" reset, LG Connect Apps), type IP by hand, fixed-IP tip.
- [ ] Auto-reconnect when the connection drops.
- [ ] Nice remote: round D-pad, big OK, hold-to-repeat volume, small vibration on press, keyboard button.
- **Done when:** Ahmed uses it a whole evening without the real remote, and the fixer gets him back when he turns Wi-Fi off and on.

## Phase 6: Google Play launch
- [ ] App icon, name (brand names only to say which TVs work, no logos).
      Icon done 2026-12-16 (Ahmed's design): dark remote on light gray #ECEEF2 (layers in res/drawable,
      wired in mipmap-anydpi-v26; monochrome = same foreground, shows as a plain bar with themed icons).
      Store PNG android/store/play-icon-512.png: run tools/make-play-icon.ps1 again after any icon change
      (it reads the icon files, needs Edge). App name: "Steady Remote" (Ahmed, 2026-12-16); Play title
      "Steady Remote for TV" (no promo words like "No Ads" in the title: Google metadata policy). No TV brand names
      in the name or title. Listing texts and Play Console answers: android/store/listing.md.
- [ ] Short privacy policy: the app only talks to TVs on the home network, nothing leaves the phone.
      Written 2026-12-16: docs/privacy-policy.md (Ahmed Heggy, contact email filled in). Ahmed chose to make the repo
      public and serve it with GitHub Pages (main, /docs): https://aheggy.github.io/tv-remote-app/privacy-policy.html
      Live since 2026-12-16; paste this URL in Play Console. Saved TVs are excluded from Android backup
      and device transfer (res/xml backup rules), so nothing leaves the phone.
- [ ] Signed release build (AAB). Google Play Console account (one-time fee; check the current price, Ahmed pays).
      Signed AAB works (2026-12-16): upload key C:\Users\P\keys\tv-remote-upload.jks (alias upload, backed up by Ahmed),
      passwords in android/keystore.properties (git-ignored). Build: cd android, gradlew bundleRelease ->
      app/build/outputs/bundle/release/app-release.aab. Raise versionCode for every upload. Run the release build on the
      phone first (v1 crashed on start from R8 packageScope, fixed in v2; see LESSONS.md).
      v3 (2026-12-16): remote never scrolls (shrinks D-pad, then keys down to 36 dp, on short screens); TV status in the
      top row ("Searching for TVs...", "Press Accept on the TV", name + Connected); tap it = TV list as a bottom sheet.
      Checked on the emulator at 360x640, 411x891, 480x1000 and as a release build. Upload v3 (v2 was never uploaded).
      v4 (2026-12-16): Final design v2. Full brightness always (no dimming; with no TV a tap opens the TV list),
      lighter keys, solid red Power, icons 26 dp (arrows 28), labels 16 sp SemiBold, D-pad 75% of the width,
      Back/Home/Mute spread over the CH/VOL height, equal row gaps. YouTube/Netflix text shrinks (15 to 12 sp) to fit.
      Input icon = standard Material Input, never mirrored. Upload v4 instead of v3 if v3 is not uploaded yet.
      v5 (2026-12-17): Design v3 (rounded-square keys, TV sheet with saved TVs + "Add TV", wide D-pad cut on its
      diagonals, one scale for every phone from RemoteDimens, even gaps, full-width media and A-D rows). versionCode 5,
      so it can be uploaded whether or not v4 was. Try it on the phone and TV first, then upload v5.
      Play Console account created and fee paid by Ahmed (2026-12-16). Next: create the app, internal test, then
      closed test with 12+ testers for 14 days (new personal account rule) before production.
      Still to do for the listing: phone screenshots (2+; remote, saved TVs, found TVs, connection helper), later with the TV.
- [ ] Internal testing → closed testing (Google's tester rules for new accounts) → public release.
- **Done when:** the app is live on Google Play.

## Phase 7: iPhone app
- [ ] Create the SwiftUI project in `ios/` in Xcode on the Mac.
- [ ] Port the same design: `TvDriver` protocol, `RemoteKey`, `SavedTv`, the same screens.
- [ ] Drivers with `URLSessionWebSocketTask` (Samsung, LG) and Network framework (Google TV TLS, Bonjour).
- [ ] Info.plist: `NSLocalNetworkUsageDescription`, `NSBonjourServices`. Request Apple's multicast
      entitlement for SSDP; until it's granted, iPhone users find Samsung/LG by typing the IP.
- [ ] Pairing keys in Keychain. Same reconnect-by-unique-ID rule.
- **Done when:** all three brands work on Ahmed's iPhone or a test iPhone.

## Phase 8: App Store launch
- [ ] Apple Developer account (yearly fee; check the current price, Ahmed pays).
- [ ] Explain clearly in the review notes what makes it different (connection fixer, mixed home, no ads),
      because Apple now rejects copies of apps that are already common.
- [ ] TestFlight, then release.

## Later (not now)
- Pricing decision (free, or about $1 one-time).
- Roku (check Roku's rules for mobile apps first), Fire TV.
- Arabic language.
