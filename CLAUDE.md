# TV Remote App

A phone app that works as a remote for smart TVs over home Wi-Fi. Free, clean, no weekly fees,
and it connects every time. Built by Ahmed, one person, part time.

Read this file and `plan.md` at the start of every session. `plan.md` says which step is next.

## Tech stack (decided by Ahmed, 2026-12-14)

Native on each phone, for the smoothest app. **Android first, iPhone after.**

| Platform | Language and UI | Tools | Folder |
|---|---|---|---|
| Android | Kotlin + Jetpack Compose (Material 3) | Android Studio, Gradle | `android/` |
| iPhone | Swift + SwiftUI | Xcode on Ahmed's Mac | `ios/` (starts at Phase 6) |

One repo, two apps. Both apps follow the same design (drivers, saved TVs, key names) so the iPhone
app is a translation of the Android one, not a new design.

Android building blocks (standard libraries first, ask before adding others):
- WebSockets (Samsung, LG): OkHttp.
- SSDP discovery (Samsung, LG): `MulticastSocket` / `DatagramSocket` with a `WifiManager.MulticastLock`.
- mDNS discovery (Google TV): Android `NsdManager`.
- TLS sockets and client certificate (Google TV): `SSLSocket` + Android Keystore; messages with protobuf-lite.
- Saved TVs: Room or DataStore. Pairing keys: encrypted with an Android Keystore key.
- Coroutines + Flow for networking, ViewModel for screen state.

iPhone building blocks (later): `URLSessionWebSocketTask`, Network framework (`NWConnection`, `NWBrowser`
for Bonjour), Keychain for pairing keys, SwiftData or a JSON file for saved TVs.

Ahmed also uses a Windows laptop. Android work can happen on either machine; iPhone work only on the Mac.

## Who it's for

People with one or more smart TVs who lost the remote, or are tired of remote apps that are
full of ads, charge every week, or can't find the TV.

## Problems it solves (from research, 2026-12-14)

1. **Ads.** Other remote apps show full-screen ads every few presses. Ours: no ads in the remote.
2. **Weekly fees.** Others charge $3 to $9 a week, even to unlock the arrow keys. Ours: every button free.
3. **Losing the TV.** The top complaint: the app can't find the TV or keeps dropping. Ours connects
   reliably, reconnects by itself, and has a "fix my connection" helper.
4. **Mixed homes.** Several TVs of different brands; apps connect to the wrong one or move buttons.
   Ours remembers every TV, switches in one tap, and keeps buttons in fixed places.

## Scope

**In (version 1):**
- Brands: **Samsung (Tizen), LG (webOS), Google TV / Android TV** (Google TV also covers TCL, Sony,
  Hisense, Philips and others that run it).
- Find TVs on the Wi-Fi automatically. Typing the IP address is only offered inside the connection fixer, not on the setup screen (Ahmed, 2026-12-15).
- Pair once, then remember the TV (see the rule below).
- Remote: power, volume, mute, arrows, OK, back, home, play/pause, typing text where the TV supports it.
- Connection fixer: step-by-step help when the TV isn't found or won't connect.
- Mixed home: list of saved TVs, rename, switch in one tap, open the last-used TV.

**Out (for now):**
- Roku (later; note Roku's docs now say control commands may not be sent from third-party mobile apps).
- Fire TV (needs developer settings on the TV).
- Infrared (IR) for old TVs: Ahmed said no.
- Pricing / ads / in-app purchase: decide later, once the app is on the store. Add no ad or payment SDK.
- Any server, account, login, cloud sync or analytics.

## Brand protocols to start with

| Brand | How we talk to it | Port | Pairing | Found by |
|---|---|---|---|---|
| Samsung Tizen (2016+) | Secure WebSocket `wss://IP:8002/api/v2/channels/samsung.remote.control?name=<base64 app name>&token=<token>`, JSON messages with `KEY_` names (`KEY_HOME`, `KEY_ENTER`, `KEY_VOLUP`...) | 8002 (8001 plain for device info `http://IP:8001/api/v2/`) | User presses Allow on the TV once, TV returns a token, we save it | SSDP |
| LG webOS | WebSocket with `ssap://` commands; arrows and OK go through a second "pointer input" socket | 3000, or 3001 secure on newer TVs | User accepts a prompt on the TV once, TV returns a client key, we save it | SSDP |
| Google TV / Android TV | Android TV Remote protocol v2: TLS socket with protobuf messages, our own client certificate | 6467 to pair, 6466 to control | TV shows a code, user types it in the app, we save our certificate | mDNS (`_androidtvremote2._tcp`) |

Notes:
- Samsung and newer LG use **self-signed TLS certificates**. Accept them only for the TV's local IP,
  never for internet hosts.
- If a Samsung user presses **Deny**, the TV blocks the app until they remove it in the TV's settings.
  The connection fixer must explain those steps.
- LG officially supports only its Connect SDK. The WebSocket route works today but could change with a
  TV update, so keep each brand in its own driver.
- Wake a Samsung or LG that is off with Wake-on-LAN (the TV setting must be on). Google TV: send the power key.

## Architecture rule: one driver per brand

The screen never talks to a TV directly. It calls a TV manager, which hands each press to that brand's driver.
Every driver has the same shape, so adding a brand never touches the screen:

```kotlin
interface TvDriver {
    suspend fun connect(tv: SavedTv): SavedTv  // pair or reconnect; returns the TV with its new pairing key
    suspend fun sendKey(key: RemoteKey)    // our own key names: UP, DOWN, LEFT, RIGHT, OK, BACK, HOME, VOLUME_UP...
    suspend fun sendText(text: String) {}  // optional, if the TV supports typing
    fun disconnect() {}
    fun setDropListener(listener: (() -> Unit)?) {}  // driver calls it once if the connection drops by itself
}
```

The iPhone app uses the same shape as a Swift `protocol TvDriver` with `async` functions.

Each driver maps our key names to the brand's names (`ok` → Samsung `KEY_ENTER`).

## Saved TVs and reconnect rule (must always hold)

- Once a TV is added, it is there when the app opens again. Never make the user pair again unless the TV forgot us.
- Save per TV, on the phone only: display name, brand, last IP address, **unique ID**, pairing key
  (Samsung token / LG client key / Android TV certificate), last-used time.
- Unique ID: Samsung `id` from `http://IP:8001/api/v2/`, LG UDN from the SSDP reply, Google TV from its mDNS
  service name / TXT record. Use whatever stays the same when the IP changes.
- Keep pairing keys in secure storage (Android Keystore on Android, Keychain on iPhone).
- On open: try the last IP. If it fails, **rescan the network and find the TV by its unique ID**, update the IP,
  and reconnect without asking the user. Only show the fixer if it still can't be found.

## Connection fixer (first version)

Checks, in this order, with plain words on screen:
1. Is the phone on Wi-Fi (not mobile data, not a guest network, no VPN)?
2. Is the TV on and on the same network? Show what the scan found.
3. Brand setting tips: LG "LG Connect Apps" on; Samsung "Deny" reset steps; Google TV must be on the same network.
4. Let the user type the TV's IP by hand, and suggest a fixed IP (DHCP reservation) in the router.

## Testing notes

- Test on a **real phone and a real TV on the same Wi-Fi**. Emulators usually can't see devices on the home network.
- Cheapest test device for Google TV: a low-cost Google TV stick or box (check the current price before buying).
- Samsung and LG need a real TV of that brand. Only add a brand Ahmed can test.
- Before app code for a brand, prove the protocol from the laptop first (a small script or `curl`).
- iPhone needs `NSLocalNetworkUsageDescription`, and `NSBonjourServices` for mDNS. SSDP multicast on iPhone may need
  Apple's multicast entitlement; until then iPhone users type the IP in the connection fixer.
- Some Android phones need the `CHANGE_WIFI_MULTICAST_STATE` permission for SSDP replies.
- Android 17 (target SDK 37) blocks the home network unless the app declares `ACCESS_LOCAL_NETWORK` and the user
  allows it ("Nearby devices"). Without it, connections to the TV just time out. SSDP and mDNS need it too.

## Learning mode (Ahmed wants to learn by building, 2026-12-14)

Ahmed works beside you in Android Studio, with Claude Code in its terminal. The goal is that he gains
real experience, not just a finished app.

- **Explain first.** Before each step, say in plain words what it does and why, in 2 or 3 sentences.
- **Small steps.** One small change at a time, never a big batch of files at once.
- **Leave parts for Ahmed.** In each step, leave one small, well-scoped piece for him to type himself
  (a function body, a button, a key mapping). Give a hint, not the answer. Then review what he wrote,
  say what's good, and explain any fix.
- **New terms.** The first time a Kotlin or Compose term appears (for example `suspend`, `@Composable`,
  `remember`, `ViewModel`, `Flow`), explain it in one simple sentence.
- **Pause to run.** After each step, stop and ask him to run it in Android Studio (on his phone or the
  emulator) and tell you what he sees, before moving on.
- If he says "just do it" for a step, do that step fully, then go back to learning mode.

## Working rules for Claude Code

- Small steps. One step of `plan.md` at a time, ending with something Ahmed can test on his TV.
- Explain what you're about to do in simple words before big changes. Ahmed is learning, so short comments in code.
- Commit after each working step, with a clear message. Tick the step in `plan.md`.
- **No servers.** The app talks only to TVs on the home network. Nothing leaves the phone.
- **Ask before** adding any paid service, any SDK that sends data (ads, analytics, crash reporting), or a new big library.
- Never commit real IP addresses, pairing keys, tokens or certificates. Use `192.168.1.50` style placeholders.
- Keep brand code inside its driver. Don't add a brand that isn't in scope without asking.
- Don't use TV brand logos; brand names only to say which TVs work.
- When something fails on a real TV, write one line in `LESSONS.md` (create it if missing) so the next session knows.

## BUILD-STORY.md rule

Every time you plan or implement anything in this repo (new feature, design change, bug fix, new brand, release), update BUILD-STORY.md in the same commit. Add a dated Change log entry (what changed, why, key files, problems and fixes), update the Build timeline, Architecture or Project map if they changed, move finished items out of Plans and future work, add new plans there, and add a lesson or concept if something new was learned. Keep it simple and beginner-friendly.
