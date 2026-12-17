# BUILD-STORY.md: how Steady Remote was built

A teaching guide. It is written so an AI tutor (or you, Ahmed) can walk through how this app was built, step by step,
in plain words. Everything here comes from the repo and its git history. Where something is not clear from the repo,
it says **"Not clear from the repo"** instead of guessing.

How to use it:
- Read sections 1 to 4 first to get the big picture.
- Section 5 is the story, in order, with commit hashes. You can look at any commit with `git show <hash>`.
- Sections 6 and 7 are for learning. Quiz answers are at the very end.
- Section 10 (Change log) grows every time something changes (see the rule in `CLAUDE.md`).

---

## 1. Overview

**What the app does.** Steady Remote turns an Android phone into a remote control for a smart TV, over the home Wi-Fi.
It finds the TV on the Wi-Fi, pairs once (you press "Accept" on the TV), remembers the TV, and reconnects by itself.
If something goes wrong, a "Let's find your TV" helper (the connection fixer) explains what to check.

**Who it is for.** People who lost their TV remote, or are tired of remote apps full of ads, weekly fees,
or that keep losing the TV. Also homes with several TVs.

**Promises of the app** (from `CLAUDE.md`):
1. No ads in the remote.
2. No weekly fees: every button is free.
3. Connects every time: reconnects by itself, and has a connection fixer.
4. Mixed homes: remembers every TV, switch in one tap, buttons never move.
5. Nothing leaves the phone: no servers, no account, no analytics.

**Which TVs work now.** Only **LG smart TVs with webOS**. Tested on Ahmed's LG TV (webOS 4.1).
Samsung (Tizen) and Google TV / Android TV are planned but **not built yet**: `TvManager.driverFor` still says
`"$brand isn't supported yet"` for them.

**Phones.** Android 8.0 and newer (`minSdk = 26`), built for Android 17 (`targetSdk = 37`).
There is no iPhone app yet (no `ios/` folder).

**Current version.** `versionCode = 4`, `versionName = "1.0"` (in `android/app/build.gradle.kts`).

**Where it is published.**
- App name on the phone: "Steady Remote". Play Store title: "Steady Remote for TV".
- Google Play Console account: created and paid (plan.md, 2026-12-16).
- The next step in `plan.md` is: create the app in Play Console, internal testing, then closed testing.
- **Not clear from the repo:** whether a build has already been uploaded to internal testing. Version 2 was
  never uploaded (plan.md says so); plan.md says to upload v4 instead of v3 "if v3 is not uploaded yet".
- The privacy policy is live on GitHub Pages: https://aheggy.github.io/tv-remote-app/privacy-policy.html
- There are no git tags or release markers in the repo.

---

## 2. Tech stack and why

Versions come from `android/gradle/libs.versions.toml`, `android/app/build.gradle.kts`
and `android/gradle/wrapper/gradle-wrapper.properties`.

| Tool or library | Version | Why it was picked (one plain sentence) |
|---|---|---|
| Kotlin (Compose compiler plugin) | 2.2.10 | Google's main language for Android, short and safe (it helps you avoid "null" crashes). |
| Jetpack Compose (via Compose BOM) | BOM 2026.02.01 | You describe the screen in Kotlin code, and it redraws by itself when data changes. |
| Material 3 (`material3`) | from the BOM | Ready-made buttons, dialogs and bottom sheets that look like modern Android. |
| Android Gradle Plugin (AGP) | 9.5.3 | The tool that turns the code into an app file (APK / AAB). |
| Gradle (wrapper) | 9.6.0 | Runs the build; `gradlew` downloads the right version by itself. |
| `androidx.core:core-ktx` | 1.10.1 | Small Kotlin helpers for Android (for example `ContextCompat`). |
| `androidx.activity:activity-compose` | 1.8.0 | Lets the activity show Compose, and asks for permissions from Compose. |
| `androidx.lifecycle` (runtime-ktx, viewmodel-compose) | 2.9.4 | The `ViewModel` that keeps the TV connection alive when the screen rotates. |
| OkHttp | 5.1.0 | A trusted library for WebSockets, which LG TVs use. |
| DataStore Preferences | 1.1.7 | Saves the list of TVs on the phone (the modern replacement for SharedPreferences). |
| JUnit | 4.13.2 | Runs the small unit tests on the laptop. |
| AndroidX test JUnit / Espresso | 1.1.5 / 3.5.1 | From the project template (on-phone tests); only an example test uses them. |
| Java target | 11 | Set by the project template. |

Things the app does **not** use (on purpose):
- No icon library: icons are small vector files in `res/drawable` (copied Material shapes).
- No ads, analytics, crash-reporting or payment SDK (rule in `CLAUDE.md`).
- No server.
- Not yet: protobuf and mDNS (`NsdManager`). They are planned for Google TV (Phase 3 and 4).

Laptop tools (not part of the app):
- `tools/lg-test.mjs`: a Node.js script that proved the LG protocol works before any app code.
- `tools/make-play-icon.ps1`, `tools/make-feature-graphic.ps1`: PowerShell scripts that make the Play Store pictures
  from the app's own icon files (using Microsoft Edge to draw them).

---

## 3. Project map

★ = the most important files. Start with those.

```
tv-remote-app/
├── CLAUDE.md                ★ The rules: what the app is, scope, protocols, architecture, working rules.
├── plan.md                  ★ The build plan, phase by phase, with a decisions log and "next session starts here".
├── LESSONS.md                 One line per thing that failed on a real TV (and how it was fixed).
├── BUILD-STORY.md             This file.
├── README.md                  Short intro.
├── docs/privacy-policy.md     Privacy policy (served by GitHub Pages).
├── tools/
│   ├── lg-test.mjs            Laptop test of the LG protocol (pair, send a command).
│   ├── make-play-icon.ps1     Makes the 512 px Play icon from the app icon files.
│   └── make-feature-graphic.ps1  Makes the 1024x500 Play feature graphic.
└── android/
    ├── settings.gradle.kts    Project name and where libraries come from.
    ├── gradle/libs.versions.toml  One list of all library versions.
    ├── keystore.properties.example  Template for the (secret, never committed) signing settings.
    ├── store/                 Play Store texts (listing.md) and pictures.
    └── app/
        ├── build.gradle.kts   ★ App id, versionCode, SDK levels, signing, R8, dependencies.
        └── src/
            ├── main/AndroidManifest.xml   Permissions (internet, local network, multicast, network state).
            ├── main/res/
            │   ├── drawable/              Icons (vector files) and the launcher icon layers.
            │   ├── mipmap-anydpi-v26/     Wires the adaptive launcher icon.
            │   ├── values/strings.xml     App name "Steady Remote".
            │   └── xml/                   Backup rules (saved TVs never leave the phone), network security config.
            ├── main/java/com/aheggy/tvremote/
            │   ├── MainActivity.kt        The app's entry point: dark theme, shows AppScreen.
            │   ├── TvManager.kt         ★ The brain (a ViewModel): state, connect, retry, scan, saved TVs, key presses.
            │   ├── tv/
            │   │   ├── TvDriver.kt      ★ The shape every brand driver must have.
            │   │   ├── LgDriver.kt      ★ Talks to LG TVs over WebSockets (pairing, keys, typing, drops).
            │   │   ├── LgManifest.kt      The "hello" message LG TVs expect (never edit by hand).
            │   │   ├── RemoteKey.kt       Our own key names (POWER, UP, OK, NETFLIX...).
            │   │   ├── SavedTv.kt         What we remember per TV; TvBrand; "is this the same TV?" rules.
            │   │   ├── SsdpScanner.kt   ★ Finds LG TVs on the Wi-Fi (SSDP) and reads their replies.
            │   │   ├── FindMovedTv.kt     Finds our TV again when the router gave it a new IP.
            │   │   ├── LocalNetwork.kt    "Is this a home-network address?" check.
            │   │   ├── WifiCheck.kt       Is the phone on Wi-Fi, mobile data or a VPN? (for the fixer)
            │   │   └── FakeDriver.kt      A pretend driver that only logs (from Phase 0).
            │   ├── data/
            │   │   ├── SavedTvStore.kt  ★ Saves the TV list on the phone (DataStore, as JSON).
            │   │   └── KeyVault.kt        Encrypts pairing keys with a key in the Android Keystore.
            │   └── ui/
            │       ├── AppScreen.kt     ★ Picks what to show: permission card, fixer, or remote; the TV list sheet.
            │       ├── RemoteScreen.kt  ★ The remote itself: layout, sizes, D-pad, Power hold, previews.
            │       ├── SavedTvList.kt     "Your TVs" list, rename/delete window.
            │       ├── FixerScreen.kt     The connection fixer ("Let's find your TV").
            │       └── theme/             Colors (RemoteColors), fonts, Material theme.
            └── test/java/com/aheggy/tvremote/tv/
                ├── SsdpReplyTest.kt       Tests for reading SSDP replies.
                ├── FindMovedTvTest.kt     Tests for "TV got a new IP".
                ├── SameTvTest.kt          Tests for "same TV?" rules.
                ├── LocalNetworkTest.kt    Tests for home-network addresses.
                └── WifiCheckTest.kt       Tests for the Wi-Fi / VPN answer.
```

---

## 4. Architecture

### The big idea: the screen never talks to the TV

The screen only knows our own key names (`RemoteKey`). It hands every press to the **TV manager**.
The manager hands it to the **driver** for that TV's brand. Only the driver knows how that brand talks.
So adding Samsung later means writing one new driver, and the screen does not change.

Note: you may hear this called a "TvController" interface. In this repo it is called **`TvDriver`**
(`android/app/src/main/java/com/aheggy/tvremote/tv/TvDriver.kt`). There is no class named TvController.

### Diagram

```
 ┌──────────────────────── Phone ─────────────────────────────────────────────┐
 │                                                                            │
 │  MainActivity ──► AppScreen (ui/AppScreen.kt)                              │
 │                     │  shows one of: PermissionCard / FixerScreen /        │
 │                     │  RemoteScreen, plus the TV list bottom sheet         │
 │                     │                                                      │
 │                     │ reads state (StateFlow<UiState>)   ▲                 │
 │                     │ calls actions (press, switchTo...) │                 │
 │                     ▼                                    │                 │
 │                TvManager (ViewModel, TvManager.kt) ──────┘                 │
 │                 │        │             │                                   │
 │                 │        │             └──► SavedTvStore ──► DataStore file │
 │                 │        │                     └─ KeyVault (Android Keystore)│
 │                 │        └──► SsdpScanner (find TVs on Wi-Fi)               │
 │                 ▼                                                          │
 │           TvDriver (interface)                                             │
 │             ├── LgDriver      ◄── built                                    │
 │             ├── SamsungDriver ◄── planned                                  │
 │             └── GoogleTvDriver◄── planned                                  │
 └─────────────────│──────────────────────────────────────────────────────────┘
                   │ WebSockets over home Wi-Fi (ws:3000 or wss:3001)
                   ▼
              LG TV (webOS)
```

### The pieces

- **UI screens** (`ui/`). Jetpack Compose functions. `AppScreen` decides what to show. `RemoteScreen` draws the remote.
  `FixerScreen` is the helper. `SavedTvList` is the "Your TVs" list inside the bottom sheet.
- **State** (`TvManager.kt`, `UiState`). One data class holds everything the screen needs: the current TV,
  the connection (`Idle`, `Connecting`, `Connected`, `Failed`), found TVs, saved TVs, is the list open, is the fixer open.
  The screen reads it with `collectAsState()` and redraws when it changes.
- **TvManager** (a `ViewModel`). The brain. Starts the app (`start`), scans (`findTvs`), connects (`connect`),
  retries, switches TVs (`switchTo`), renames and deletes, and sends key presses (`press`).
- **Drivers** (`tv/TvDriver.kt`, `tv/LgDriver.kt`). One per brand. Each has `connect`, `sendKey`, `sendText`,
  `disconnect` and `setDropListener`. `TvManager.driverFor(brand)` picks the right one.
- **Discovery** (`tv/SsdpScanner.kt`). Sends an SSDP "any LG TVs here?" message on the Wi-Fi and collects answers
  for 3 seconds. Each answer becomes a `FoundTv` (IP, unique ID, brand).
- **Saved TVs** (`data/SavedTvStore.kt`). The list of TVs as JSON in one DataStore file. The pairing key is
  encrypted first by `KeyVault`. The file is left out of Android backup (`res/xml/*_rules.xml`).

### How one button press travels from the screen to the TV

Example: you tap **OK**.

1. `RemoteScreen.kt` → the OK box's `clickable` calls `press(RemoteKey.OK)`.
2. `press` (inside `RemoteScreen`) makes a short vibration. If a TV is connected it calls `onPress(key)`;
   if not, it opens the TV list instead.
3. `AppScreen.kt` passed `onPress = manager::press`, so this calls `TvManager.press(RemoteKey.OK)`.
4. `TvManager.press` checks we are `Connected`, then starts a coroutine (`viewModelScope.launch`) and calls
   `driver.sendKey(RemoteKey.OK)`.
5. `LgDriver.sendKey` asks `commandFor(RemoteKey.OK)`, which says: LG calls it `Button("ENTER")`.
6. A `Button` goes on the **pointer socket** as plain text: `type:button\nname:ENTER\n\n`.
   (Volume, media and apps go on the **main socket** as JSON `ssap://...` requests instead.)
7. The LG TV moves its selection. Done.

If step 6 fails (the TV slept, Wi-Fi blinked), `TvManager.press` catches the error, reconnects with
`connect(tv, thenSend = key)` and sends the press again once connected.

### What happens when the app opens

`MainActivity` → `AppScreen` asks for the "nearby devices" (local network) permission if needed →
`TvManager.start()` → loads saved TVs → if there is a last-used TV, `connect(last)` with its saved pairing key
(no prompt on the TV). If that fails: scan, look for the same unique ID at a new IP (`findMovedTv`), and try again.
Then retries after 1, 3 and 8 seconds (only for automatic reconnects). Only then show "Not connected. Tap for help".

---

## 5. Build timeline

Times are the commit times from `git log`. A few early ones look out of order (for example a 13:29 commit listed
before a 09:54 one); that is just how those first commits were recorded. The order below is the real git order.

### Phase A: Plan and set up (2026-12-14)

**Built:** the rules and the plan, an empty Android project, a remote screen whose buttons only log, and the
driver shape.
- `d1167a7` CLAUDE.md, plan.md and README.
- `4df01d0` Learning mode section in CLAUDE.md (explain first, small steps, leave parts for Ahmed).
- `05226fb` Android project created (Compose, min SDK 26, package `com.aheggy.tvremote`), `.gitignore`, and
  `.gitattributes` so `gradlew` keeps Mac line endings.
- `213719a` First `RemoteScreen.kt`: fixed buttons that log their key.
- `3c4f442` `TvDriver`, `RemoteKey`, `SavedTv`, `FakeDriver`. Buttons go through the driver. Phase 0 done.

**Key files:** `CLAUDE.md`, `plan.md`, `RemoteScreen.kt`, `tv/TvDriver.kt`, `tv/RemoteKey.kt`.

### Phase B: First real connection to an LG TV (2026-12-14 to 12-15)

**Built:** the LG driver, typing the IP, pairing, saving the TV with an encrypted key, and reconnecting on reopen.
- `668724f` The big first version: `LgDriver` (ws 3000 then wss 3001, pairing prompt, pointer socket),
  `TvManager`, `SavedTvStore` + `KeyVault`, the Android 17 local-network permission, an IP box, and
  `tools/lg-test.mjs`. Built and ran on the emulator only.
- `1f18b83` Plan note: test on the real TV next.

**Problems and fixes:**
- **LG blocked the pairing certificate.** The TV answered "403 pairing rejected: blacklisted certificate detected".
  LG now blocks the public test certificate in its Connect SDK manifest. Fix: when that error comes, register again
  with the same manifest **without** its signature. Proven on the laptop first (`6fa816f`), then in the app (`6c4ca44`).
  See `LgDriver.register` and `unsignedManifest`.
- **Port 3000 refused WebSockets** on this LG. Only secure `wss` on port 3001 works. The driver already tries
  3000 then 3001, so it works (noted in `LESSONS.md`).
- **USB debugging greyed out on a Samsung Galaxy phone.** Samsung's "Auto Blocker" must be off (`9c94b34`).

- `afa98ad` Saving the TV and reconnecting on reopen work on the real TV (ticked in plan.md).
- `027923b` Plan note for the next step.

### Phase C: Find TVs on the Wi-Fi, and the "new IP" fix (2026-12-15)

**Built:** SSDP discovery, the "TVs on your Wi-Fi" list, and finding the TV again after the router gives it a new IP.
- `3cb458f` `SsdpScanner.kt` with tests. **Ahmed wrote** the multicast permission line and `parseSsdpReply`.
- `1d60751` Scan on first launch and on "Change TV"; tap a found TV to connect. **Ahmed wrote** `FoundTvRow`.
- `26c552d` Plan note.
- `27ea605` If the saved IP doesn't answer: scan, match the same unique ID and brand at a new IP, reconnect
  silently (`tv/FindMovedTv.kt` + tests).
- `c1009b8` Plan note: how to test this at home.
- `a9c172a` **Ahmed's decision:** no "type the IP" box on the setup screen. Typing the IP moves into the
  connection fixer.

**Key files:** `tv/SsdpScanner.kt`, `tv/FindMovedTv.kt`, `TvManager.kt`.
**Not clear from the repo:** whether the found-TVs list and the new-IP reconnect were tried at home with the LG
(plan.md still has those boxes unticked).

### Phase D: The connection fixer (2026-12-15)

- `751250e` Fixer screen with 4 steps, opened from "No TVs found". Back closes it.
- `9781261` Step 1 is live: shows if the phone is on Wi-Fi, mobile data, or a VPN (`tv/WifiCheck.kt` + tests).
- `9d69e12` Step 2 shows scan results; LG tip ("LG Connect Apps"); step 4 types the IP; fixed-IP tip.
  "Help me connect" opens it when connecting fails.

**Key files:** `ui/FixerScreen.kt`, `tv/WifiCheck.kt`.

### Phase E: Mixed home and reliability (2026-12-15)

- `120db9d` Saved TVs list: switch in one tap, rename, delete (with "are you sure?"). The "same TV?" rule moves to
  `SavedTv.isSameTvAs`, with tests (`ui/SavedTvList.kt`).
- `925a50b` Auto-reconnect: drivers report drops with `setDropListener`; `LgDriver` pings every 15 s to notice
  silent drops; retries after 1, 3 and 8 s; tries again when Wi-Fi returns or the app reopens.

### Phase F: Remote screen design versions (2026-12-15 to 12-16)

The remote was redesigned many times, each time from Ahmed's feedback:
- `a4a33f4` "Nicer remote": round D-pad, big OK, hold-to-repeat (after 400 ms, every 120 ms), vibration, Type window.
- `2536a7c` Dark redesign: Power only after a **0.5 s hold** with a filling ring, YouTube/Netflix buttons,
  CH/VOL bars, a "More" sheet. New `RemoteKey`s and their LG mappings. Icons as vector files.
- `9e467c1` The More sheet's buttons move onto the main screen.
- `6d5249b` Compact layout with every button on the main screen.
- `5f25f80` The remote fills the whole screen.
- `e3e18a2` A quick tap on Power: shake + "HOLD" for 1.5 s instead of a popup message.
- `4077672`, `d04f850`, `8143e37` Layout tuning: D-pad position, CH/VOL row, equal gaps, the real TV name
  (LG driver asks the TV's model name).
- `4b4512d` "Final design": sizes worked out from the real screen size, a split D-pad (four ring-shaped arrow keys
  with gaps), one icon size and one label style, previews for small, normal and large phones.
- `d9e0ae6` Plan: walkthrough and learning sessions wait until after the Play launch.

**Key file:** `ui/RemoteScreen.kt` (functions `DPad`, `ArrowShape`, `PowerButton`, `HoldKey`).

### Phase G: App icon (2026-12-16)

- `9910c69` First icon (D-pad with red OK dot), template robot images removed, 512 px Play icon by script.
- `ece625e` **Ahmed's design:** a dark remote on light gray `#ECEEF2`.
- `3c2f7f9` The Play icon script now reads the real icon files, so the store icon always matches.

### Phase H: Privacy and Play Store preparation (2026-12-16)

- `34c1826` Privacy policy draft (`docs/privacy-policy.md`).
- `c61c380` Saved TVs are left out of Android backup and device transfer (the keys could not be decrypted on
  another phone anyway, and the policy says nothing leaves the phone).
- `d24638a`, `6841b6e` Developer name and contact in the policy; the policy is live on GitHub Pages.
- `9f43f88` App name: **Steady Remote**.
- `9728d27` Play listing texts and Console answers (`android/store/listing.md`). Title without promo words like
  "No Ads" (Google's rules).
- `4e1a1a5` Feature graphic (1024x500).
- `b7f0cc2` Plan: screenshots later.

**Problems and fixes:**
- Play Console rejected the 24-bit icon PNG → made a 32-bit PNG (`3a083c0`).
- Play Console rejected the feature-graphic PNG → saved as JPEG (`fbe2f0e`).

### Phase I: Release build, signing and the crash fix (2026-12-16)

- `5284403` Release signing reads the upload key from `android/keystore.properties`, which is never committed
  (`.gitignore` has `*.jks`, `*.keystore`, `keystore.properties`). An example file shows the 4 values.
- `4bfe5e1` Plan: the signed release bundle (AAB) works.
- `4634fa5` **Crash fix, versionCode 2.** The release build crashed on start with `IllegalAccessError` in
  `kotlin.sequences`. Cause: the template's R8 setting `packageScope` only covered androidx/kotlin/kotlinx, so R8
  shrank only part of the app and broke it. Fix: R8 over the whole app (removed `packageScope`). Lesson: **always run
  the release build on a phone before uploading** (`LESSONS.md`).

### Phase J: Remote v3 and v4 (2026-12-16)

- `4998160` **v3 (versionCode 3).** The remote never scrolls: on short screens the D-pad, then the keys (down to 36 dp),
  shrink. The top row shows the TV status ("Searching for TVs...", "Press Accept on the TV", name + Connected).
  Tapping it opens the TV list as a bottom sheet.
- `8ffb07a` **v4 (versionCode 4), "Final design v2".** Always full brightness (no dimming; with no TV, a tap opens
  the TV list). Colors: background `#121214`, keys `#2A2A2E`, white icons, solid red Power. Icons 26 dp, labels 16 sp.

### Phase K: Design v3, rounded squares (2026-12-17)

Committed together on 2026-12-17 (Ahmed asked to commit before his test on the TV); still to try on his phone and TV:
- Every small button and Power are rounded squares (14 dp corners); the Power hold ring follows that shape.
- A small `>` after the TV name; the TV sheet shows saved TVs with an online dot, brand and a check on the
  current one, plus an "Add TV" row that opens the found-TVs list.
- YouTube/Netflix pills with equal width and plain white icons; Back/Home/Mute as three wide keys between CH and VOL.
- D-pad: a wide rounded rectangle (1.5 times wider than tall), cut on its diagonals into 4 arrow keys; a wide OK.
- Icons redrawn with the exact Material "Filled" shapes (still vector files, no icon library).
- Media and A–D rows span the full width (4 equal keys, 56 dp tall); YouTube/Netflix labels 16 sp Bold.
- One scale for every phone: all sizes in `RemoteDimens` (the 411 dp reference phone), times one scale factor.
- Even gaps: a flexible `Gap()` (Spacer with weight 1f, at least 8 dp) between all six sections and below the last.

### New brands

None yet. Samsung and Google TV are Phase 4 in `plan.md`. `CLAUDE.md` says to add a brand only when Ahmed has a
TV of that brand to test on.

---

## 6. Key concepts to learn

Each concept: a short beginner explanation, then where it lives. Paths start at
`android/app/src/main/java/com/aheggy/tvremote/` unless shown in full.

1. **Composable functions (Jetpack Compose).** A function marked `@Composable` describes a piece of screen. Compose
   calls it again (recomposes) when the data it reads changes, so you never "update" the screen by hand.
   → `ui/RemoteScreen.kt`, `RemoteScreen()`; `ui/AppScreen.kt`, `AppScreen()`.

2. **Layouts: Row, Column, Box, weight.** `Row` puts things side by side, `Column` stacks them, `Box` layers them.
   `Modifier.weight(1f)` means "take a fair share of the space left". → `ui/RemoteScreen.kt`, `RemoteScreen()`
   (the six rows) and `AppButton()` (the two equal pills).

3. **BoxWithConstraints and one scale factor.** A Box that tells its content how much room it really has. The remote
   was designed on a 411 dp phone; every size lives in one `RemoteDimens` and is multiplied by one number (the scale),
   so the remote looks the same on every phone, just bigger or smaller. → `ui/RemoteScreen.kt`, `RemoteDimens`,
   `remoteLayout()`, `RemoteScreen()`.

4. **State in Compose: `remember` and `mutableStateOf`.** A value the screen keeps between redraws; changing it
   redraws the screen. → `ui/RemoteScreen.kt`, `PowerButton()` (`showHold`, `quickTaps`) and `HoldKey()` (`pressed`).

5. **ViewModel.** A class that lives longer than the screen (it survives rotating the phone), so the TV connection
   stays open. → `TvManager.kt`, `class TvManager : AndroidViewModel`.

6. **StateFlow and UI state.** `UiState` is one data class with everything the screen needs. `TvManager` keeps it in a
   `MutableStateFlow` and changes it with `_state.update { it.copy(...) }`. The screen reads it with `collectAsState()`.
   → `TvManager.kt`, `UiState`, `state`; `ui/AppScreen.kt`, `AppScreen()`.

7. **Coroutines and `suspend`.** A `suspend` function can wait (for the network) without freezing the screen.
   `viewModelScope.launch { ... }` starts one in the background; it stops by itself when the ViewModel ends.
   → `tv/TvDriver.kt` (all `suspend fun`); `TvManager.kt`, `press()` and `connect()`.

8. **Timeouts and waiting for an answer.** `withTimeoutOrNull(5_000) { ... }` gives up after 5 s. A
   `CompletableDeferred` is a box that someone fills later; the code waits on it with `await()`.
   → `tv/LgDriver.kt`, `exchange()` and `onMainMessage()`.

9. **Flow from Android callbacks (`callbackFlow`).** Turns "Android calls me when the network changes" into a stream
   of values the screen can collect. → `tv/WifiCheck.kt`, `wifiChecks()`; used in `ui/FixerScreen.kt`.

10. **Interfaces (one driver per brand).** An interface is a promise of which functions a class has. The manager only
    knows the `TvDriver` shape, so any brand fits in. → `tv/TvDriver.kt`; `TvManager.kt`, `driverFor()`.

11. **enum, sealed interface, data class, `when`.** `enum class RemoteKey` is a fixed list of names. `sealed interface
    Connection` is a fixed set of states. `data class SavedTv` holds values and can `copy()`. `when` over them must
    cover every case, so Kotlin warns you if a key has no LG mapping. → `tv/RemoteKey.kt`; `TvManager.kt`, `Connection`;
    `tv/LgDriver.kt`, `commandFor()`.

12. **WebSockets.** A connection that stays open so both sides can send messages any time (unlike a web page request).
    LG uses two: a main one for JSON `ssap://` commands and a "pointer" one for arrows and OK.
    → `tv/LgDriver.kt`, `openSocket()`, `openPointerSocket()`, `sendKey()`.

13. **JSON messages with ids.** Each request gets an id; the TV's answer has the same id, so we know which request it
    answers. → `tv/LgDriver.kt`, `request()`, `exchange()`.

14. **Pairing tokens (client keys).** The first time, the TV shows "Accept this app?". When accepted it sends a secret
    "client key". Next time we send that key and the TV lets us in without asking. → `tv/LgDriver.kt`, `register()`,
    `registerWith()`; saved by `data/SavedTvStore.kt`.

15. **Self-signed certificates, safely.** Newer LG TVs use secure `wss://` with a certificate nobody signed. The app
    accepts it **only** for the TV's home-network IP. → `tv/LgDriver.kt`, `makeClient()` (`hostnameVerifier`);
    `tv/LocalNetwork.kt`, `isLocalIp()`; `res/xml/network_security_config.xml`.

16. **SSDP discovery (UDP multicast).** The phone sends one "who is there?" message to a group address
    (`239.255.255.250:1900`) and devices answer. A `MulticastLock` stops the phone from dropping those answers.
    → `tv/SsdpScanner.kt`, `scan()`, `parseSsdpReply()`.
    (mDNS with `NsdManager` is the planned way for Google TV; it is **not built yet**.)

17. **Unique ID vs IP address.** The router can give the TV a new IP, but its unique ID (from the SSDP reply) stays the
    same. So the app finds "its" TV by ID. → `tv/FindMovedTv.kt`, `findMovedTv()`; `tv/SavedTv.kt`, `isSameTvAs()`.

18. **DataStore (instead of SharedPreferences).** A small file on the phone for app data. This app stores the whole TV
    list as one JSON text in it. SharedPreferences is **not** used. → `data/SavedTvStore.kt`, `save()`, `all()`.

19. **Android Keystore encryption.** The Keystore holds an AES key the app can use but never read out. Pairing keys are
    encrypted with it before saving. → `data/KeyVault.kt`, `encrypt()`, `decrypt()`, `secretKey()`.

20. **Backup rules.** XML files that tell Android what it may copy to the cloud or a new phone. The saved TVs are
    excluded. → `android/app/src/main/res/xml/data_extraction_rules.xml`, `backup_rules.xml`.

21. **Permissions.** Declared in the manifest; some are also asked at run time. Android 17 asks the user before an app
    reaches the home network (`ACCESS_LOCAL_NETWORK`). → `AndroidManifest.xml`; `ui/AppScreen.kt`, `AppScreen()`
    (`rememberLauncherForActivityResult`), `hasLocalNetworkPermission()`.

22. **Retries and auto-reconnect.** If the TV doesn't answer: rescan for a new IP, then wait 1, 3, 8 s and try again.
    A ping every 15 s notices a silent drop. → `TvManager.kt`, `connect()`, `onDriverDropped()`, `reconnectIfFailed()`;
    `tv/LgDriver.kt`, `pingInterval` in `makeClient()`, `onDropped()`.

23. **Touch gestures: hold to repeat, hold to power.** `pointerInput` + `detectTapGestures(onPress = ...)` sees the
    finger go down and up, so a key can repeat while held, and Power only fires after 0.5 s.
    → `ui/RemoteScreen.kt`, `HoldKey()` and `PowerButton()`.

24. **Animation.** `Animatable` is a number that moves smoothly over time; `keyframes` lists exact positions (the shake).
    → `ui/RemoteScreen.kt`, `PowerButton()`.

25. **Custom shapes and drawing.** A `Shape` tells Compose a box's outline; `clip(shape)` uses it for drawing and for
    which taps count. `drawBehind` draws lines (the Power ring). → `ui/RemoteScreen.kt`, `ArrowShape`, `PowerButton()`.

26. **Previews.** `@Preview` functions let Android Studio draw a screen without running the app, here at three phone
    sizes. → `ui/RemoteScreen.kt`, `RemoteScreenPreview()` and `PreviewFrame()`.

27. **Unit tests.** Small checks that run on the laptop (no phone). They test pure functions like reading an SSDP reply.
    → `android/app/src/test/java/com/aheggy/tvremote/tv/*Test.kt`.

28. **R8 (shrinking; the newer ProGuard).** For release builds, R8 removes unused code and renames classes to make the
    app small. Set up wrongly, it can break the app (it did here). → `android/app/build.gradle.kts`, `optimization { enable = true }`;
    `LESSONS.md`.

29. **Signing.** Every Play upload must be signed with your private upload key. Its passwords live in a file that is
    never committed. → `android/app/build.gradle.kts`, `signingConfigs`; `android/keystore.properties.example`.

30. **AAB, versionCode and Play Console tracks.** An AAB is the file you upload to Play. Every upload needs a bigger
    `versionCode`. Play has tracks: internal testing (you), closed testing (for new personal accounts: 12+ testers for
    14 days), then production. → `android/app/build.gradle.kts`, `versionCode`; `android/store/listing.md`, section 5.

---

## 7. Lessons: a learning path through the code

Easiest first. Each lesson: goal, files, what to look for, quiz (answers at the end of this file).

### Lesson 1: The plan and the rules
- **Goal:** know what the app promises and how work is organized.
- **Open:** `CLAUDE.md`, `plan.md`, `LESSONS.md`.
- **Look for:** the scope (in / out), the protocol table, the "one driver per brand" rule, the reconnect rule,
  and the "Next session starts here" part of plan.md.
- **Quiz:** Q1.1, Q1.2, Q1.3.

### Lesson 2: Our own key names and the driver shape
- **Goal:** understand the contract between the app and any TV brand.
- **Open:** `tv/RemoteKey.kt`, `tv/TvDriver.kt`, `tv/FakeDriver.kt`, `tv/SavedTv.kt`.
- **Look for:** `enum class`, `interface`, `suspend fun`, `data class`, and why `pairingKey` is hidden in `toString()`.
- **Quiz:** Q2.1, Q2.2, Q2.3.

### Lesson 3: How the app starts
- **Goal:** follow the app from the icon tap to the remote on screen.
- **Open:** `MainActivity.kt`, `ui/AppScreen.kt` (`AppScreen`, `topStatus`).
- **Look for:** `setContent`, the dark theme, the permission request, `LaunchedEffect`, and `when { ... }` choosing
  permission card / fixer / remote.
- **Quiz:** Q3.1, Q3.2.

### Lesson 4: Compose layout of the remote
- **Goal:** read a Compose screen.
- **Open:** `ui/RemoteScreen.kt`: `RemoteScreen`, `IconKey`, `ColorKey`, `AppButton`, `RockerBar`, the previews.
- **Look for:** the six rows, `Row` / `Column` / `Box`, `Modifier.size`, `weight(1f)`, `spacedBy`.
  Open the Design view in Android Studio to see the previews.
- **Quiz:** Q4.1, Q4.2, Q4.3.

### Lesson 5: State and the ViewModel
- **Goal:** see how the screen and the brain talk.
- **Open:** `TvManager.kt` (top: `Connection`, `UiState`, `state`), `ui/AppScreen.kt` (`collectAsState`).
- **Look for:** `MutableStateFlow`, `_state.update { it.copy(...) }`, and how `topStatus()` turns state into words.
- **Quiz:** Q5.1, Q5.2.

### Lesson 6: One button press, end to end
- **Goal:** trace a press from finger to TV (section 4 above).
- **Open:** `ui/RemoteScreen.kt` (`press`), `TvManager.kt` (`press`), `tv/LgDriver.kt` (`sendKey`, `commandFor`).
- **Look for:** `viewModelScope.launch`, the `try/catch` that reconnects and resends, `Ssap` vs `Button` vs `Launch`.
- **Quiz:** Q6.1, Q6.2, Q6.3.

### Lesson 7: Saving TVs safely
- **Goal:** understand saving on the phone and encrypting secrets.
- **Open:** `data/SavedTvStore.kt`, `data/KeyVault.kt`, `res/xml/data_extraction_rules.xml`.
- **Look for:** JSON with `JSONObject` / `JSONArray`, `pairingKeyEncrypted`, AES/GCM, why `decrypt` can return null.
- **Quiz:** Q7.1, Q7.2.

### Lesson 8: Finding TVs on the Wi-Fi
- **Goal:** understand SSDP discovery.
- **Open:** `tv/SsdpScanner.kt`, `test/.../SsdpReplyTest.kt`.
- **Look for:** the `M-SEARCH` message, the `MulticastLock`, the 3-second loop, `parseSsdpReply` (written by Ahmed),
  and how the tests feed it fake replies.
- **Quiz:** Q8.1, Q8.2.

### Lesson 9: Talking to an LG TV
- **Goal:** understand WebSockets, pairing and the certificate fallback.
- **Open:** `tv/LgDriver.kt` (`connect`, `register`, `registerWith`, `unsignedManifest`, `exchange`, `onMainMessage`,
  `makeClient`), `tools/lg-test.mjs`, `LESSONS.md`.
- **Look for:** trying ws 3000 then wss 3001, the "blacklisted certificate" fallback, waiting up to a minute while the
  TV shows its prompt, `hostnameVerifier`.
- **Quiz:** Q9.1, Q9.2, Q9.3.

### Lesson 10: Staying connected
- **Goal:** see how the app reconnects without the user.
- **Open:** `TvManager.kt` (`connect`, `onDriverDropped`, `reconnectIfFailed`), `tv/FindMovedTv.kt`,
  `tv/WifiCheck.kt`, `MainActivity.onStart`.
- **Look for:** `RETRY_DELAYS_MS`, `rescanned`, `quiet`, the 15 s ping, Wi-Fi coming back.
- **Quiz:** Q10.1, Q10.2.

### Lesson 11: Gestures, animation and custom shapes
- **Goal:** read the hardest UI code.
- **Open:** `ui/RemoteScreen.kt`: `HoldKey`, `PowerButton`, `ArrowShape`, `RemoteDimens`, `remoteLayout`.
- **Look for:** `detectTapGestures(onPress)`, `tryAwaitRelease()`, `Animatable`, `keyframes`, `Path.combine`,
  how one scale factor sizes everything, and what happens on very short screens.
- **Quiz:** Q11.1, Q11.2.

### Lesson 12: Release build and Google Play
- **Goal:** know how a version gets to the store, and what can go wrong.
- **Open:** `android/app/build.gradle.kts`, `android/keystore.properties.example`, `android/store/listing.md`,
  `LESSONS.md`, `.gitignore`.
- **Look for:** `versionCode`, `signingConfigs`, `optimization`, which files must never be committed, the testing path.
- **Quiz:** Q12.1, Q12.2, Q12.3.

---

## 8. How to run, build and release

All commands run in the `android` folder. On Windows use `gradlew.bat` (or `.\gradlew` in PowerShell);
on the Mac use `./gradlew`.

**Run on a phone (debug):**
1. Phone: turn on Developer options and USB debugging (on a Samsung Galaxy, turn off "Auto Blocker" first).
2. Open the `android` folder in Android Studio, pick the phone at the top, press **Run**.
   Or from a terminal: `gradlew installDebug`.
3. Use a real phone on the same Wi-Fi as the TV. The emulator usually can't see TVs on the home network.

**Other useful commands:**
- Build a debug APK: `gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- Unit tests: `gradlew test`
- Lint (code checks): `gradlew lintDebug` → report in `app/build/reports/lint-results-debug.html`
- LG protocol test from the laptop (repo root): `node tools/lg-test.mjs`

**Release build:**
1. Make sure `android/keystore.properties` exists (copy `keystore.properties.example`, fill in your own path and
   passwords). It is git-ignored and must never be committed. Keep a backup of the upload key file.
2. Raise `versionCode` by 1 in `android/app/build.gradle.kts` (every upload needs a bigger number; it is 4 now).
3. **Test the release build on the phone first** (R8 can break things that work in debug):
   `gradlew assembleRelease`, then install `app/build/outputs/apk/release/app-release.apk`
   (for example `adb install -r app/build/outputs/apk/release/app-release.apk`). Open it and press some buttons.
4. Build the upload file: `gradlew bundleRelease` → `app/build/outputs/bundle/release/app-release.aab`.
5. Commit the versionCode change.

**Upload to Google Play** (from `android/store/listing.md`):
1. Play Console → your app → Test and release → Testing → **Internal testing** → Create new release.
2. Upload `app-release.aab`, write short release notes, save, review, roll out.
3. Add yourself as a tester and install from the Play link.
4. Then **closed testing**: at least 12 testers opted in for 14 days in a row (rule for new personal accounts).
5. Then apply for production access and release.

---

## 9. Plans and future work

From `plan.md`, `LESSONS.md` and the code:

**Waiting for a test on the real TV:**
- Design v3 (rounded squares, new TV sheet, one scale for every phone): committed as versionCode 5, not yet tried
  on Ahmed's phone and TV. Upload v5 after that try.
- Found-TVs list, new-IP reconnect, the connection fixer, saved-TVs list, auto-reconnect: written; plan.md boxes
  for these are still unticked until they are tried on the TV.
- New LG key mappings not yet tried on the TV: CHANNELUP/DOWN, MENU (Settings), Input picker, RED to BLUE,
  rewind / stop / fast-forward, YouTube and Netflix launch.
- Typing text (`LgDriver.sendText`): the Keyboard button has no action yet (Ahmed, 2026-12-16); the Type window code is kept.

**Google Play (Phase 6):**
- Create the app in Play Console, upload to internal testing, then closed testing (12+ testers, 14 days), then production.
- Phone screenshots for the listing (remote, saved TVs, found TVs, connection helper), later with the TV.

**More brands (Phase 3 and 4):**
- Samsung and Google TV drivers: written 2026-12-17, to compile and test on real TVs.
- Wake-on-LAN for LG (needs the LG's MAC; Samsung has it now).
- Only add a brand Ahmed can test on a real TV.

**iPhone (Phase 7 and 8):** a SwiftUI app in `ios/`, the same design (`TvDriver` protocol, `RemoteKey`, `SavedTv`),
then the App Store.

**Learning:** code walkthroughs and learning sessions after the Play launch (Ahmed, 2026-12-16).
This file is the guide for them.

**Later:** pricing decision, Roku, Fire TV, Arabic language.

**Small clean-ups lint suggests (warnings, not errors):** unused template colors in `res/values/colors.xml`,
newer versions of core-ktx and activity-compose, the `mipmap-anydpi-v26` folder name.

---

## 10. Change log

Newest at the bottom. Each entry: what changed, why, key files, problems and fixes.

- **2026-12-14** Plan, rules, Android project, remote that logs, `TvDriver` shape (Phase 0). First LG driver,
  pairing, saved TV with encrypted key (`668724f`).
- **2026-12-15** LG works on the real TV after the unsigned-manifest fallback (`6c4ca44`). SSDP discovery,
  new-IP reconnect, connection fixer, saved-TVs list, auto-reconnect, nicer remote.
- **2026-12-16** Many remote redesigns, app icon, privacy policy, app name "Steady Remote", Play listing, signing,
  release crash fixed (R8, versionCode 2), v3 (never scrolls, bottom sheet), v4 (Final design v2).
- **2026-12-17** Added this file, `BUILD-STORY.md`, and the "BUILD-STORY.md rule" in `CLAUDE.md`.
  - State today: versionCode 4 committed. Lint: 0 errors, 16 warnings.
  - Design v3 (rounded squares, new TV sheet, wide D-pad, Material Filled icons) is built and checked in the previews
    on the emulator. Committed with the fixes below; still to try on Ahmed's phone and TV.
  - Problem found while checking previews: on a small phone (360 dp) "YouTube" was cut to "YouTu…". Fix: the pill
    text shrinks a little (14 sp down to 11 sp) only when it doesn't fit.
  - Key files: `BUILD-STORY.md`, `CLAUDE.md` (and, uncommitted, `ui/RemoteScreen.kt`, `ui/AppScreen.kt`,
    `ui/SavedTvList.kt`, `res/drawable/ic_*.xml`).
- **2026-12-17 (later, part of design v3)** Small remote fix from Ahmed:
  - Media row and A–D row now span the full width: 4 keys share each row (`weight(1f)`), 56 dp tall, 8 dp apart,
    so their outer edges line up with the bars and the top row. 8 dp between the two rows.
  - YouTube / Netflix labels: 16 sp Bold. If "YouTube" doesn't fit, both pills use 8 dp padding and a 6 dp icon gap
    (measured once with `rememberTextMeasurer`, so both pills always match).
  - `remoteSizes` / `sizesFor` updated: the two bottom rows are now a fixed 56 + 8 + 56 dp, with one row gap fewer.
  - Problem: on a 360 dp phone "YouTube" at 16 sp Bold still shows as "YouTu…" even with the tight padding
    (about 62 dp of room, the word needs about 67 dp). Solved by the next entry: text now scales and fits.
  - New concept: measuring text before drawing it (`rememberTextMeasurer`, in `RemoteScreen()`).
  - Key file: `ui/RemoteScreen.kt` (`RemoteScreen`, `AppButton`, `sizesFor`).

- **2026-12-17 (later, part of design v3)** The layout is FINAL; make it look the same on every phone:
  - Why: on other screen sizes the old code moved sizes around (keys 44-64 dp, D-pad and bars took leftovers), so the
    remote looked a little different on each phone.
  - What: every size is now in one `RemoteDimens` data class, with the values of the reference phone (411 x 891 dp,
    remote area 411 x 819 dp). `remoteLayout()` works out one scale = smaller of width / 411 and height / 819,
    kept between 0.75 and 1.3, and multiplies every dp and sp by it. Width is capped at 480 dp on tablets (centered).
    Extra height on taller phones goes evenly into the six spaces above, between and below the rows.
  - Text: `FitText` keeps every label on one line; with a big font size setting it shrinks instead of wrapping.
  - Tap targets: keys never smaller than 44 dp.
  - Problem: a 320 x 640 phone has only 568 dp of room, but the remote at the smallest scale with 44 dp keys needs
    about 620 dp. Fix: on such short screens the gaps and then the D-pad shrink, so nothing is cut off (changed again below).
    That phone looks slightly tighter than the others.
  - The remote now makes its own side padding (scaled); `AppScreen` pads only the permission card and the fixer.
  - Previews: 320x640, 411x891 (reference), 430x932, 360x800, 600x960 tablet.
  - Key files: `ui/RemoteScreen.kt` (`RemoteDimens`, `remoteLayout`, `FitText`), `ui/AppScreen.kt`.

- **2026-12-17 (later, part of design v3)** Three last fixes on the final layout, then design v3 committed and pushed:
  - **Bottom rows full width everywhere.** The media row and the A-D row were one `Column` with their own small gap,
    and on short phones the D-pad shrank in width too, so the rows did not line up with it. Now each is its own
    `Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap))` with four `weight(1f)` keys,
    inside the same side padding as every other row. Only the key height scales.
  - **Even vertical spacing.** The column no longer uses `spacedBy(rowGap)` plus top/bottom padding. Between every two
    sections, and below the last one, there is a `Gap()` = `Spacer(Modifier.weight(1f))`. The six gaps share the
    leftover height equally; no section stretches. `remoteLayout()` makes sure each gap gets at least 8 dp: on a
    very short screen (320 x 640) the CH/VOL block gives up height first, then the D-pad gets a little shorter
    but keeps its full width, so its edges still line up. `rowGap`, `bottomRowsGap` and `edgeGap` are gone.
  - **YouTube / Netflix never cut off.** The label shrinks step by step down to 12 sp, with no "…". On a 320 dp phone
    with 130% font size even 12 sp did not fit ("YouTub"), so in that case the pill's side padding also gets
    smaller (down to 2 dp), measured with `rememberTextMeasurer` (new small class `PillLook`).
  - Previews: added "Small phone 320x640, font 130%". Checked on the emulator: 320x640, 360x800, 411x891,
    430x932, 600x960, 480x1000 (large), 411x914 (normal) and 320x640 at font 130%.
  - New concept: `Spacer(Modifier.weight(1f))` shares free space, like springs between the sections.
  - Key file: `ui/RemoteScreen.kt` (`RemoteScreen`, `remoteLayout`, `Gap`, `FitText`, `AppButton`, `PillLook`).

- **2026-12-17 (later)** Small clean-ups after a read-through of the whole repo:
  - `plan.md` now lists design v3 as **v5**, and `versionCode` is 5 (`app/build.gradle.kts`). Why: Google Play
    refuses an upload with a number it has already seen, and v4 may already be uploaded.
  - The "couldn't reach the TV" message only shows the "LG Connect Apps" tip for LG TVs (`brandTip` in
    `TvManager.kt`). Why: when Samsung and Google TV arrive, they must not get an LG tip. The typed-IP path in
    `connectToIp` still assumes LG, with a comment that the fixer must ask the brand once there are more.
  - Play/Pause: kept the first press = pause (most often a video is playing), and explained the guess in a comment
    in `LgDriver.kt`.
  - Typos and spacing in `parseSsdpReply` (`SsdpScanner.kt`). No behavior change.
  - Not built here (no Android SDK in this session): build and run the unit tests in Android Studio.

- **2026-12-17 (not compiled yet)** Google TV / Android TV and Samsung support, next to LG (versionCode 6):
  - Why: Ahmed asked for both brands (Sony, TCL, Philips, Hisense, Chromecast with Google TV; Samsung Tizen 2016+).
  - Shape: the existing `TvDriver` interface is the common "controller" (connect, sendKey incl. Power/YouTube/Netflix,
    sendText, disconnect, drop listener). New drivers: `tv/androidtv/AndroidTvDriver.kt` (TLS + protobuf, pairing code
    on 6467, control on 6466, certificate in the Android Keystore) and `tv/SamsungDriver.kt` (wss 8002, Allow popup,
    token). `TvManager.driverFor` picks by the saved brand. The remote screen design is unchanged.
  - Finding TVs: `TvScanner` runs SSDP (LG + Samsung, Samsung confirmed at `http://IP:8001/api/v2/`) and mDNS
    (`MdnsScanner`, `_androidtvremote2._tcp`) together. Typed IPs in the fixer: `BrandProbe.detectBrand`.
  - Power on: a Samsung with a saved MAC gets Wake-on-LAN (`WakeOnLan.kt`) when Power is tapped while not connected.
  - Around the remote: "Type the code shown on your TV" dialog, brand-specific status ("Press Allow on your TV"),
    plain-word errors ("TV not found on Wi-Fi", "TV is off", "Code was wrong, try again"), short notices (Toast),
    TV names in the found list, Samsung and Google TV tips in the fixer. The Keyboard button opens the Type window.
  - Shared: `LocalTls.kt` (accept a TV's self-signed certificate for its local IP only), now also used by `LgDriver`.
  - Protobuf: a ~100-line reader/writer (`Proto.kt`) instead of the protobuf library and its Gradle plugin.
  - Studied: androidtvremote2 (Apache-2.0) for the Android TV protocol; samsungtvws (LGPL-3.0) only for facts.
    Credits in `THIRD-PARTY-NOTICES.md`.
  - Tests: `ProtoTest`, `PairingSecretTest` (checked against the Python formula), `WakeOnLanTest`, `SamsungTest`,
    `MdnsFoundTest`, a Samsung case in `SsdpReplyTest`.
  - Problem: the cloud session had no Android SDK, so none of this was compiled or run. Ahmed builds it in Android Studio.
  - New concepts: TLS client certificates, Android Keystore key pairs, protobuf, mDNS, Wake-on-LAN
    (`docs/learning/android-tv-pairing.md`, `docs/learning/samsung-pairing.md`).

**How to test without these TVs at home:**
- Google TV: a Chromecast with Google TV or a Google TV Streamer, or any cheap Google TV stick (check the price
  first), on any TV's HDMI. A friend's Sony, TCL, Philips or Hisense with Google TV works the same.
- Samsung: a friend's or family member's Samsung (2016 or newer), or a store demo TV only if staff allow it.
  Tap Power while it's off only after turning on "Power on with mobile" in its settings.
- Check: it shows in the list with its name → pair (code / Allow) → every button → close and reopen the app
  (no new code / popup) → turn the TV off and on → Keyboard in a YouTube search box.

---

## Quiz answers

**Lesson 1**
- Q1.1 *Which TV brands are in version 1, and which works today?* Samsung, LG, Google TV are in scope; only LG works today.
- Q1.2 *Where do you write it when something fails on a real TV?* One line in `LESSONS.md`.
- Q1.3 *Why does the app have no server?* A rule from `CLAUDE.md`: the app talks only to TVs on the home network,
  nothing leaves the phone (privacy, and no running costs).

**Lesson 2**
- Q2.1 *Why does the screen use `RemoteKey.OK` and not LG's "ENTER"?* So the screen doesn't depend on any brand;
  each driver translates our names to its own.
- Q2.2 *What does `connect` return, and why?* The `SavedTv` with anything new filled in (like the pairing key),
  so the manager can save it.
- Q2.3 *Why does `SavedTv.toString()` hide the pairing key?* It is a secret; logs could leak it.

**Lesson 3**
- Q3.1 *What does the app show before it may use the home network?* The permission card ("Allow access to your TV").
- Q3.2 *Which function picks what the top row says?* `topStatus()` in `ui/AppScreen.kt`.

**Lesson 4**
- Q4.1 *What makes YouTube and Netflix exactly the same width?* Both have `Modifier.weight(1f)` in the same `Row`.
- Q4.2 *Why is the remote inside `BoxWithConstraints`?* To know the real width and height, work out one scale from them, and size every key with it,
  so the remote fits without scrolling.
- Q4.3 *What are `@Preview` functions for?* To see the screen in Android Studio without running the app.

**Lesson 5**
- Q5.1 *Why is `TvManager` a ViewModel?* It survives screen rotation, so the TV connection and state are kept.
- Q5.2 *How does the screen learn that the TV connected?* `TvManager` updates `UiState.connection`; the screen
  collects the `StateFlow` with `collectAsState()` and redraws.

**Lesson 6**
- Q6.1 *What happens if you press a key while no TV is connected?* A short vibration, then the TV list opens.
- Q6.2 *Which LG socket does Volume Up use, and which does OK use?* Volume Up: the main socket
  (`ssap://audio/volumeUp`). OK: the pointer socket (`name:ENTER`).
- Q6.3 *What happens if sending fails?* `TvManager.press` reconnects with `connect(tv, thenSend = key)` and sends again.

**Lesson 7**
- Q7.1 *Where is the encryption key kept?* In the Android Keystore; the app can use it but never read it out.
- Q7.2 *Why may `decrypt` return null, and what then?* For example on a different phone (the key isn't there).
  Then the user simply pairs again.

**Lesson 8**
- Q8.1 *Why take a `MulticastLock`?* Many phones drop group (multicast) messages to save battery; the lock turns that off
  while scanning.
- Q8.2 *Why does the scan store TVs by unique ID?* So a TV that answers twice is listed once, and because the ID stays
  the same when the IP changes.

**Lesson 9**
- Q9.1 *What does the LG driver do when the TV says "blacklisted certificate"?* Registers again with the same manifest
  without its signature (`unsignedManifest()`).
- Q9.2 *Why is accepting a self-signed certificate safe here?* Only for the TV's own home-network IP
  (`hostnameVerifier` + `isLocalIp`), never for internet hosts.
- Q9.3 *How long does the driver wait while the TV shows its Accept prompt?* About a minute (10 s, plus 50 s more once
  the prompt is shown).

**Lesson 10**
- Q10.1 *What does the app try when the saved IP doesn't answer?* Scan the Wi-Fi, find the same unique ID and brand at
  a new IP, and reconnect without asking.
- Q10.2 *How does the app notice a silent drop?* OkHttp pings every 15 s; if the TV doesn't answer, the socket fails
  and `onDropped` tells the manager.

**Lesson 11**
- Q11.1 *Why can't a quick tap turn the TV off?* `PowerButton` only sends after a 0.5 s hold; a quick tap shakes the
  button and shows "HOLD".
- Q11.2 *How does each D-pad arrow only react to taps on its own part?* Its box covers the whole D-pad, but
  `clip(ArrowShape)` cuts it to its own area, and taps outside the shape go to the other arrows.

**Lesson 12**
- Q12.1 *What must change before every Play upload?* `versionCode` must go up.
- Q12.2 *Why test the release build on the phone?* R8 changes the code for release; v1 crashed on start because of it.
- Q12.3 *Which files must never be committed?* The upload key (`*.jks`, `*.keystore`), `keystore.properties`,
  and the LG test key `tools/.lg-client-key` (and never real IPs or pairing keys).
