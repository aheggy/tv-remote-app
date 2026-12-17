# How Samsung TV pairing works

Samsung Smart TVs with Tizen (2016 and newer). Code: `android/.../tv/SamsungDriver.kt`, `SamsungInfo.kt`, `WakeOnLan.kt`.

## The big picture

1. **Find:** the app asks the Wi-Fi with **SSDP** "any `RemoteControlReceiver` here?". Samsung TVs answer.
2. **Confirm:** the app opens `http://<tv-ip>:8001/api/v2/`, a small info page every Samsung TV serves. It gives
   the TV's name, model, its unique ID (we keep it, so we find the TV again when its IP changes), its Wi-Fi
   **MAC address**, and whether it's on.
3. **Connect:** a secure **WebSocket** to `wss://<tv-ip>:8002/api/v2/channels/samsung.remote.control?name=<app name in Base64>`.
4. **Send keys:** small JSON messages with Samsung key names like `KEY_ENTER`.

## WebSocket, in simple words

A normal web request is "ask once, get one answer". A **WebSocket** stays open, like a phone call: the app can send
a key any time, and the TV can tell the app things too (for example "my keyboard just opened").
**wss** is the secure kind (TLS, like HTTPS). The TV's certificate is self-signed, so we accept it, but only for the
TV's home-network IP.

## The Allow popup and the token

- The **first** time, the TV shows "Allow Steady Remote?" with **Allow** and **Deny**. The app shows
  "Press Allow on your TV" and waits up to 45 seconds.
- On **Allow**, the TV's first message (`ms.channel.connect`) carries a **token**: a password made just for our app.
- The app saves the token, encrypted with the Android Keystore, and adds `&token=<token>` to the address every later
  time. The TV sees it and lets us in with no popup.
- On **Deny** (`ms.channel.unauthorized`), the TV **remembers** the Deny and blocks the app until you remove it:
  Settings → General → External Device Manager → Device Connection Manager → Device List → delete "Steady Remote".
  The app shows these steps and a Try again button.
- Older TVs (2016-2017) may let us in with no token at all. That's fine too.

`name=` is the app name in **Base64**: a way to write any text with only letters, digits, `+`, `/` and `=`, so it
is safe inside a web address. "Steady Remote" becomes `U3RlYWR5IFJlbW90ZQ==`.

## A key press

```json
{"method": "ms.remote.control",
 "params": {"Cmd": "Click", "DataOfCmd": "KEY_VOLUP", "Option": "false", "TypeOfRemote": "SendRemoteKey"}}
```

Samsung's blue button is called `KEY_CYAN`. Play and pause are two keys, so the app remembers which it sent last.

**Apps** (YouTube, Netflix) open with the TV's app command `ed.apps.launch` and the app's Samsung ID. The app first
asks the TV for its list of installed apps, to use the right ID and launch type.

**Typing** works while the TV's on-screen keyboard is open (the TV sends `ms.remote.imeStart`). The text is sent in
Base64.

## Turning the TV on: Wake-on-LAN

When a Samsung is off, its Wi-Fi is mostly asleep too, so the WebSocket can't reach it.
**Wake-on-LAN** still works: the network chip listens for one special "**magic packet**":

```
FF FF FF FF FF FF  then the TV's MAC address 16 times  (102 bytes)
```

The app sends it to everyone on the home network (a "broadcast", `192.168.1.255`), and only the TV with that MAC
wakes up. That's why we save the MAC from the info page. The TV setting must be on: **"Power on with mobile"**
(or "Network standby"), usually under Settings → General → Network → Expert settings.

In the app: when the TV isn't connected and you tap **Power**, the app sends the magic packet, waits a few seconds,
and connects.

## Where this came from

The protocol is public knowledge from many open-source projects. We checked facts (message and event names, app
IDs) against **samsungtvws** (https://github.com/xchwarze/samsung-tv-ws-api). Its license is **LGPL-3.0**, so we
did not copy any of its code; ours is written from scratch. See `THIRD-PARTY-NOTICES.md`.

## Words to know

- **SSDP:** a "who's here?" shout on the Wi-Fi that devices answer.
- **WebSocket:** a connection that stays open both ways.
- **Token:** a password the TV makes for one app.
- **Base64:** text-safe way to write any data.
- **MAC address:** the network chip's fixed hardware address, like `aa:bb:cc:dd:ee:ff`.
- **Wake-on-LAN:** waking a device with a magic packet.
