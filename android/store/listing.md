# Google Play listing: Steady Remote

Everything to copy into Play Console, in the order Play Console asks for it.
Keep it true to what the app does **today**: only LG works now. Update the texts when Samsung / Google TV ship.

## 1. Create app (Home → Create app)

| Field | Value |
|---|---|
| App name | Steady Remote for TV |
| Default language | English (United States) |
| App or game | App |
| Free or paid | Free (can't be changed to paid later) |
| Declarations | Tick both (Developer Program Policies, US export laws) |

The title must not contain promotional words like "No Ads", "Free", "Best" (Google's metadata policy).

## 2. Store listing (Grow → Store presence → Main store listing)

**App name** (max 30): `Steady Remote for TV` (20)

**Short description** (max 80):

```
Free remote for your LG smart TV. No ads, no weekly fees, reconnects by itself.
```

**Full description** (max 4000):

```
Steady Remote turns your phone into a remote for your LG smart TV, over your home Wi-Fi.

No ads. No weekly fees. Every button free.

• Finds your TV on the Wi-Fi by itself
• Pair once: accept on the TV, and the app remembers it
• Reconnects by itself, even when your router gives the TV a new address
• "Help me connect" guide when the TV can't be found
• Several TVs? Save them all, rename them, switch in one tap
• Full remote: power off, volume, mute, channels, arrows, OK, back, home, input, settings, play/pause, rewind, fast-forward, stop, color buttons A to D, and quick buttons for YouTube and Netflix
• Hold to repeat arrows and volume, with a light vibration on every press

Private by design
The app talks only to your TV on your home network. No account, no servers, no analytics. Nothing about you leaves your phone.

Works with
LG smart TVs with webOS. Your phone and TV must be on the same Wi-Fi, and "LG Connect Apps" must be on in the TV's settings. Support for Samsung and Google TV is coming.

Steady Remote is an independent app and is not affiliated with LG Electronics, YouTube or Netflix. All brand names are trademarks of their owners.
```

**Graphics:**

| Item | Size | Status |
|---|---|---|
| App icon | 512 x 512 PNG | Ready: `android/store/play-icon-512.png` |
| Feature graphic | 1024 x 500 PNG/JPG | Ready: `android/store/feature-graphic.jpg` (Play rejected the PNG; remake: `tools/make-feature-graphic.ps1`, then save as JPEG) |
| Phone screenshots | 2 to 8; 1080 px+ wide recommended | Take on the phone (Power + Volume down): remote, saved TVs list, found TVs, connection helper |

## 3. Store settings (Grow → Store presence → Store settings)

| Field | Value |
|---|---|
| Category | Tools |
| Tags | Remote control, Tools (pick the closest ones offered) |
| Email | aa.heggy@gmail.com |
| Website | (leave empty) |
| Phone | (leave empty) |

## 4. App content (Policy → App content)

| Section | Answer |
|---|---|
| Privacy policy | https://aheggy.github.io/tv-remote-app/privacy-policy.html |
| App access | All functionality is available without any access restrictions (no login) |
| Ads | No, my app does not contain ads |
| Content rating | Start questionnaire. Category: "All other app types". Answer **No** to violence, sexuality, language, drugs, gambling, user interaction/sharing content, sharing location, digital purchases, web browsing. Expected result: Everyone / 3+ |
| Target audience | 18 and over (simplest: avoids the Families rules; can be widened later). "Could appeal to children?" No |
| News app | No |
| Data safety | See below |
| Government app | No |
| Financial features | My app doesn't provide any financial features |
| Health | My app does not have any health features |
| Advertising ID | No, my app doesn't use advertising ID |

**Data safety:**
- "Does your app collect or share any of the required user data types?" → **No**.
  Why: nothing is sent to the developer or any third party. Button presses and typed text go straight to the
  user's own TV on their home network, at their request. Saved TVs stay on the phone (left out of Android backup).
- Google's form then skips the encryption and deletion questions.

## 5. Testing path (new personal account rule)

1. **Internal testing** (Test and release → Testing → Internal testing): upload `app-release.aab`, add yourself
   as a tester, install from the Play link on your phone. No review wait. Good for checking the release build.
2. **Closed testing**: at least **12 testers opted in for 14 days in a row** (Google's rule for personal
   accounts created after Nov 13, 2023). Testers need a Google account and an Android phone; they don't need an LG TV
   to count, but feedback from LG owners is the most useful.
3. **Apply for production access** (Dashboard), answer Google's questions about the test, then release.

Each upload needs a higher `versionCode` in `android/app/build.gradle.kts`.

## Before going public

- Test every button on the real LG TV (some LG mappings are still untested, see plan.md).
- Try the release build on the phone (R8 can break things that work in debug).
