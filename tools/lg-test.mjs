// Laptop test for LG webOS TVs (Phase 1, step 1).
// Proves we can pair with the TV and send it a command before writing app code.
//
// Run from the repo folder:   node tools/lg-test.mjs
// It asks for the TV's IP. The first time, accept the prompt on the TV.
// The TV's "client key" is saved in tools/.lg-client-key (never committed),
// so the second run should NOT show the prompt again.

import { readFile, writeFile } from "node:fs/promises";
import { createInterface } from "node:readline/promises";

const KEY_FILE = new URL("./.lg-client-key", import.meta.url);

// --- 1. Ask for the TV's IP and check it's a home-network address ---------

const rl = createInterface({ input: process.stdin, output: process.stdout });
const ip = (await rl.question("TV IP address (like 192.168.1.50): ")).trim();
rl.close();

// Only home-network addresses. We switch off certificate checks for the TV
// below, so we must never point this at an internet host.
const isLocal = /^(10\.\d+|192\.168|172\.(1[6-9]|2\d|3[01]))\.\d+\.\d+$/.test(ip);
if (!isLocal) {
  console.log("That doesn't look like a home-network IP (10.x, 172.16-31.x, 192.168.x).");
  process.exit(1);
}

// --- 2. The "hello" message LG expects ------------------------------------
// The "signed" part and its signature are public, from LG's own Connect SDK.
// The TV checks the signature, so don't change anything inside "signed".

const SIGNATURE =
  "eyJhbGdvcml0aG0iOiJSU0EtU0hBMjU2Iiwia2V5SWQiOiJ0ZXN0LXNpZ25pbmctY2VydCIsInNpZ25hdHVyZVZlcnNpb24iOjF9." +
  "hrVRgjCwXVvE2OOSpDZ58hR+59aFNwYDyjQgKk3auukd7pcegmE2CzPCa0bJ0ZsRAcKkCTJrWo5iDzNhMBWRyaMOv5zWSrthlf7G1" +
  "28qvIlpMT0YNY+n/FaOHE73uLrS/g7swl3/qH/BGFG2Hu4RlL48eb3lLKqTt2xKHdCs6Cd4RMfJPYnzgvI4BNrFUKsjkcu+WD4OO2" +
  "A27Pq1n50cMchmcaXadJhGrOqH5YmHdOCj5NSHzJYrsW0HPlpuAx/ECMeIZYDh6RMqaFM2DXzdKX9NmmyqzJ3o/0lkk/N97gfVRLW" +
  "5hA29yeAwaCViZNCP8iC9aO0q9fQojoa7NQnAtw==";

const MANIFEST = {
  appVersion: "1.1",
  manifestVersion: 1,
  permissions: [
    "LAUNCH", "LAUNCH_WEBAPP", "APP_TO_APP", "CLOSE", "TEST_OPEN", "TEST_PROTECTED",
    "CONTROL_AUDIO", "CONTROL_DISPLAY", "CONTROL_INPUT_JOYSTICK",
    "CONTROL_INPUT_MEDIA_RECORDING", "CONTROL_INPUT_MEDIA_PLAYBACK", "CONTROL_INPUT_TV",
    "CONTROL_POWER", "CONTROL_TV_SCREEN", "READ_APP_STATUS", "READ_CURRENT_CHANNEL",
    "READ_INPUT_DEVICE_LIST", "READ_NETWORK_STATE", "READ_RUNNING_APPS",
    "READ_TV_CHANNEL_LIST", "WRITE_NOTIFICATION_TOAST", "READ_POWER_STATE",
    "READ_COUNTRY_INFO", "CONTROL_INPUT_TEXT", "CONTROL_MOUSE_AND_KEYBOARD",
    "READ_INSTALLED_APPS", "READ_SETTINGS",
  ],
  signatures: [{ signature: SIGNATURE, signatureVersion: 1 }],
  signed: {
    appId: "com.lge.test",
    created: "20140509",
    localizedAppNames: { "": "LG Remote App", "ko-KR": "리모컨 앱", "zxx-XX": "ЛГ Rэмotэ AПП" },
    localizedVendorNames: { "": "LG Electronics" },
    permissions: [
      "TEST_SECURE", "CONTROL_INPUT_TEXT", "CONTROL_MOUSE_AND_KEYBOARD", "READ_INSTALLED_APPS",
      "READ_LGE_SDX", "READ_NOTIFICATIONS", "SEARCH", "WRITE_SETTINGS", "WRITE_NOTIFICATION_ALERT",
      "CONTROL_POWER", "READ_CURRENT_CHANNEL", "READ_RUNNING_APPS", "READ_UPDATE_INFO",
      "UPDATE_FROM_REMOTE_APP", "READ_LGE_TV_INPUT_EVENTS", "READ_TV_CURRENT_TIME",
    ],
    serial: "2f930e2d2cfe083771f68e4fe7bb07",
    vendorId: "com.lge",
  },
};

// --- 3. Small helpers -------------------------------------------------------

// Open a WebSocket, or give up after a few seconds.
function open(url) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url);
    const timer = setTimeout(() => { ws.close(); reject(new Error("timed out")); }, 5000);
    ws.onopen = () => { clearTimeout(timer); resolve(ws); };
    ws.onerror = () => { clearTimeout(timer); reject(new Error("could not connect")); };
  });
}

// Wait for the next message from the TV with this id.
function waitFor(ws, id, seconds) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(`no answer for "${id}"`)), seconds * 1000);
    ws.addEventListener("message", function onMessage(event) {
      const msg = JSON.parse(event.data);
      if (msg.id !== id) return;
      if (msg.type === "response" && msg.payload?.pairingType === "PROMPT") {
        console.log(">>> Look at the TV and press Accept / Yes. Waiting up to 60 seconds...");
        return; // keep waiting for "registered"
      }
      clearTimeout(timer);
      ws.removeEventListener("message", onMessage);
      resolve(msg);
    });
  });
}

// Send one ssap:// command and wait for the TV's answer.
let nextId = 1;
async function sendRequest(ws, uri, payload = {}) {
  const id = `req_${nextId++}`;
  ws.send(JSON.stringify({ type: "request", id, uri, payload }));
  const answer = await waitFor(ws, id, 5);
  console.log(`${uri} ->`, answer.type === "error" ? `ERROR: ${answer.error}` : "ok");
  return answer;
}

// --- 4. Connect: port 3000 (plain) first, then 3001 (secure) ---------------

let ws;
try {
  ws = await open(`ws://${ip}:3000`);
  console.log("Connected on port 3000 (plain).");
} catch {
  console.log("Port 3000 didn't answer, trying 3001 (secure)...");
  // The TV's certificate is self-signed, so we skip the check.
  // Safe only because we checked above that the IP is on the home network.
  process.env.NODE_TLS_REJECT_UNAUTHORIZED = "0";
  try {
    ws = await open(`wss://${ip}:3001`);
    console.log("Connected on port 3001 (secure).");
  } catch {
    console.log("Couldn't reach the TV on 3000 or 3001.");
    console.log("Check: TV is on, same Wi-Fi as the laptop, 'LG Connect Apps' is on, IP is right.");
    process.exit(1);
  }
}

// --- 5. Pair (or reuse the saved client key) --------------------------------

const savedKey = await readFile(KEY_FILE, "utf8").then((s) => s.trim()).catch(() => null);
console.log(savedKey ? "Found a saved client key, reusing it." : "No saved key, the TV will ask.");

// The same manifest without "signed" and "signatures".
// Since a 2026 firmware update, LG TVs block the old public test certificate,
// but still accept an unsigned manifest (see LESSONS.md).
const { signed, signatures, ...UNSIGNED_MANIFEST } = MANIFEST;

// Say hello to the TV with one manifest; returns the TV's answer.
async function register(id, manifest) {
  const payload = { forcePairing: false, pairingType: "PROMPT", manifest };
  if (savedKey) payload["client-key"] = savedKey;
  ws.send(JSON.stringify({ type: "register", id, payload }));
  return waitFor(ws, id, 60).catch((e) => ({ type: "error", error: e.message }));
}

let reg = await register("register_0", MANIFEST);
if (reg.type !== "registered" && /blacklisted certificate/i.test(reg.error ?? "")) {
  console.log("TV blocks the signed manifest. Trying again unsigned...");
  reg = await register("register_1", UNSIGNED_MANIFEST);
}
if (reg.type !== "registered") {
  console.log("Pairing failed:", reg.error ?? JSON.stringify(reg));
  process.exit(1);
}
await writeFile(KEY_FILE, reg.payload["client-key"]);
console.log("Paired! Client key saved to tools/.lg-client-key (not committed).");

// --- 6. Send a command ------------------------------------------------------

await sendRequest(ws, "ssap://audio/volumeUp");
// The other things the app needs. Each should say "ok", not ERROR (an ERROR here means a missing permission).
await sendRequest(ws, "ssap://audio/volumeDown");
await sendRequest(ws, "ssap://system/getSystemInfo");          // the TV's model name
await sendRequest(ws, "ssap://com.webos.service.networkinput/getPointerInputSocket"); // arrows, OK, back, home
await sendRequest(ws, "ssap://media.controls/pause");

// TODO(Ahmed): make the TV show a message in its corner (a "toast").
// Use sendRequest with uri "ssap://system.notifications/createToast"
// and a payload object with one field: message.

ws.close();
console.log("Done.");
