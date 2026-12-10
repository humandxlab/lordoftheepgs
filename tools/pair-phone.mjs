// Acts as the phone page for the emulator check: encrypts a login to the TV's key exactly the way the
// browser does (WebCrypto), then prints the relay body or posts it.
// Usage: node pair-phone.mjs '<qr url>' '<payload json>' [--post]
// A payload of @env builds an Xtream login from REAL_XTREAM_URL, REAL_XTREAM_USER and REAL_XTREAM_PASS, so a
// real login never appears on a command line.
const [qr, payloadText, mode] = process.argv.slice(2);
const { subtle } = globalThis.crypto;
const u = new URL(qr);
const code = u.searchParams.get("c");
const k = new URLSearchParams(u.hash.slice(1)).get("k");
const b64u = (buf) => Buffer.from(buf).toString("base64url");
const enc = new TextEncoder();
const tvKey = await subtle.importKey("spki", Buffer.from(k, "base64url"), { name: "ECDH", namedCurve: "P-256" }, false, []);
const mine = await subtle.generateKey({ name: "ECDH", namedCurve: "P-256" }, true, ["deriveBits"]);
const bits = await subtle.deriveBits({ name: "ECDH", public: tvKey }, mine.privateKey, 256);
const hk = await subtle.importKey("raw", bits, "HKDF", false, ["deriveKey"]);
const key = await subtle.deriveKey(
  { name: "HKDF", hash: "SHA-256", salt: enc.encode(code), info: enc.encode("matriarch-pair-v1") },
  hk, { name: "AES-GCM", length: 256 }, false, ["encrypt"]);
const iv = crypto.getRandomValues(new Uint8Array(12));
const fields = { type: "", server: "", username: "", password: "", m3u: "", portal: "", mac: "", epg: "", ...(payloadText === "@env"
  ? { type: "xtream", server: process.env.REAL_XTREAM_URL ?? "", username: process.env.REAL_XTREAM_USER ?? "", password: process.env.REAL_XTREAM_PASS ?? "" }
  : JSON.parse(payloadText)) };
const ct = await subtle.encrypt({ name: "AES-GCM", iv, additionalData: enc.encode(code) }, key, enc.encode(JSON.stringify(fields)));
const body = JSON.stringify({ v: 1, epk: b64u(await subtle.exportKey("spki", mine.publicKey)), iv: b64u(iv), ct: b64u(ct) });
if (mode === "--post") {
  const r = await fetch(`${u.origin}/pair/api/${code}`, { method: "POST", headers: { "Content-Type": "application/json" }, body });
  console.log(`phone post: ${r.status}`);
} else {
  console.log(body);
}
