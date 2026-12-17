# Third-party notices

Steady Remote's code is written for this app. These open-source projects were studied while writing it.

## androidtvremote2 (Apache License 2.0)

https://github.com/tronikos/androidtvremote2, Copyright the androidtvremote2 authors.

Studied for the Android TV Remote protocol v2: the pairing steps, message field numbers (from Google's open-source
"polo" pairing protocol), the pairing secret formula, feature bits and ping handling. Our Kotlin code in
`android/app/src/main/java/com/aheggy/tvremote/tv/androidtv/` follows the same protocol. Apache-2.0 allows this with
credit: http://www.apache.org/licenses/LICENSE-2.0

## samsungtvws (GNU LGPL 3.0)

https://github.com/xchwarze/samsung-tv-ws-api

Consulted only to check protocol facts (event names, the text-input message, app IDs). No code was copied.
