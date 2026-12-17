# How Google TV / Android TV pairing works

This covers Sony, TCL, Philips, Hisense and every other TV or box that runs Google TV or Android TV
(Chromecast with Google TV too). Code: `android/.../tv/androidtv/`.

## The big picture

1. The app finds the TV on the Wi-Fi with **mDNS** (the TV announces `_androidtvremote2._tcp`).
2. **Pairing, once:** the app connects to port **6467**. The TV shows a 6-character code. You type it in the app.
3. **Remote, every time:** the app connects to port **6466** and sends key presses.

Both connections are **TLS**: the same lock that HTTPS websites use.

## TLS and certificates, in simple words

- TLS scrambles everything sent, so nobody else on the Wi-Fi can read or change it.
- A **certificate** is an ID card. It holds a **public key** (anyone may see it) that belongs to a **private key**
  (kept secret). Only the owner of the private key can "sign" with it, which proves the ID card is theirs.
- Usually only the server (a website) shows an ID card. Here **both sides do**: the TV shows its certificate,
  and our app shows its own.
- The TV made its own certificate ("self-signed"), so no company vouches for it. We accept it anyway, but
  only for a home-network IP like `192.168.1.50` (`LocalTls.kt`).
- Our app makes its certificate once, the first time, inside the **Android Keystore**
  (`AndroidTvCertificate.kt`). The private key never leaves the phone's secure storage. Even our app can't
  read it out; it can only ask the Keystore to sign with it.

## Why the code?

TLS proves "this is the same TV as last time", but not "this is the TV in my living room" the first time.
The code proves that: only someone looking at the TV screen can see it.

The app doesn't send the code itself. It sends a **secret** worked out from the code:

```
secret = SHA-256( our modulus, our exponent, TV's modulus, TV's exponent, last 4 code characters )
```

- **Modulus and exponent** are the two numbers inside an RSA public key.
- **SHA-256** is a "hash": it turns any data into 32 bytes. The same input always gives the same bytes, and you
  can't go backwards from the bytes to the input.
- The **first 2 code characters** are a check: they must equal the first byte of the secret. So the app can tell
  you "Code was wrong, try again" before bothering the TV (`pairingSecret` in `AndroidTvMessages.kt`).

The TV works out the same secret on its side. If both match, the TV saves **our certificate** and trusts it from
then on. That is why the app never asks for the code again: next time we show the same certificate on port 6466
and the TV lets us in. If the TV is reset (or the app's data is cleared), the TV doesn't know us any more:
the app notices, and pairs again with a new code.

## The messages: protobuf

Messages are **protobuf**: a compact format where each field is sent as "field number + value". Each message is
sent with its length in front. The app has its own tiny reader and writer (`Proto.kt`), about 100 lines,
instead of the full protobuf library.

Pairing on 6467 (each step is one message, and the TV answers each one):

| App sends | TV answers | Meaning |
|---|---|---|
| PairingRequest | PairingRequestAck | "Hello, I want to pair" |
| Options | Options | "I can type a 6-character hex code" |
| Configuration | ConfigurationAck | "OK: you show the code, I type it". **The code appears on the TV now.** |
| Secret | SecretAck | the proof from the code. Status 402 = wrong code |

Remote on 6466:

- The TV sends **configure** (what it supports); the app answers with what both support.
- The TV sends **remote_start** when it's ready for keys.
- The TV sends a **ping** every 5 seconds; the app answers with the same number. Nothing for 16 seconds means the
  TV is gone, and the app reconnects by itself.
- Keys are Android key codes: OK = 23 (`DPAD_CENTER`), Home = 3, Back = 4, Volume up = 24...
- YouTube and Netflix open with an **app link** (`https://www.youtube.com`): the TV picks the app for that link.
- Typing works only while a text box is open on the TV (the TV tells us with its "IME" messages).

## Where this came from

Google never published a full guide. We studied the open-source project **androidtvremote2**
(https://github.com/tronikos/androidtvremote2, **Apache-2.0** license, the library Home Assistant uses), whose
field numbers come from Google's own open-source pairing code ("polo"). Apache-2.0 lets us study and reuse it with
credit; see `THIRD-PARTY-NOTICES.md`. Our Kotlin code is our own, written for this app.

## Words to know

- **mDNS / Bonjour:** devices announcing their name and services on the Wi-Fi, no router setup needed.
- **TLS:** the encryption and ID check behind HTTPS.
- **Certificate:** an ID card with a public key.
- **Android Keystore:** the phone's safe for keys.
- **Hash (SHA-256):** a one-way fingerprint of some data.
- **Protobuf:** a compact message format from Google.
