// Rainium's multiplayer messages in JavaScript, byte for byte the same as NetProtocol.java and
// RelayProtocol.java (Java's DataOutputStream: big-endian numbers, writeUTF strings).

export const NET_VERSION = 3;
export const RELAY_VERSION = 1;
export const PART = 28 * 1024, RELAY_PART = 240 * 1024;
export const MAX_MESSAGE = 256 * 1024;
export const HARD_MAX_BLOB = 32 << 20;

export const S_WELCOME = 1, S_WEARING = 2, S_PART = 3, S_NEED = 4, S_NOTICE = 5;
export const C_HELLO = 1, C_OUTFIT = 2, C_PART = 3, C_FETCH = 4, C_ADMIN_OPEN = 5, C_ADMIN_RUN = 6;
export const KIND_OWN = 0, MODE_OWN = 0;
export const R_CHALLENGE = 0x60, R_LOGIN = 0x61, R_READY = 0x62, R_DENIED = 0x63;

// ------------------------------------------------------------------ writing

class Writer {
  constructor() { this.parts = []; this.length = 0; }
  bytes(b) { this.parts.push(b); this.length += b.length; return this; }
  byte(v) { return this.bytes(Uint8Array.of(v & 0xff)); }
  bool(v) { return this.byte(v ? 1 : 0); }
  short(v) { return this.bytes(Uint8Array.of((v >> 8) & 0xff, v & 0xff)); }
  int(v) { const b = new Uint8Array(4); new DataView(b.buffer).setInt32(0, v); return this.bytes(b); }
  long(v) { const b = new Uint8Array(8); new DataView(b.buffer).setBigInt64(0, v); return this.bytes(b); }
  utf(s) {
    const enc = modifiedUtf8(s);
    if (enc.length > 65535) throw new Error("string too long");
    return this.short(enc.length).bytes(enc);
  }
  uuid(u) {
    const hex = u.replace(/-/g, "");
    return this.long(BigInt.asIntN(64, BigInt("0x" + hex.slice(0, 16)))).long(BigInt.asIntN(64, BigInt("0x" + hex.slice(16))));
  }
  done() {
    const out = new Uint8Array(this.length);
    let at = 0;
    for (const p of this.parts) { out.set(p, at); at += p.length; }
    return out;
  }
}

/** Java's modified UTF-8: NUL as two bytes, characters outside the BMP as two 3-byte surrogates. */
function modifiedUtf8(s) {
  const out = [];
  for (let i = 0; i < s.length; i++) {
    const c = s.charCodeAt(i);   // UTF-16 units, so surrogates come out one by one, as Java does
    if (c >= 1 && c <= 0x7f) out.push(c);
    else if (c <= 0x7ff) out.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
    else out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
  }
  return Uint8Array.from(out);
}

const clip = (s, n) => (s.length <= n ? s : s.slice(0, n));

export function welcome(server, maxOutfitBytes) {
  return new Writer().byte(S_WELCOME).int(NET_VERSION).byte(MODE_OWN).bool(true).int(maxOutfitBytes)
    .utf(clip(server, 100)).bool(true).bool(false).done();
}

/** worn: [{kind, hash, size, name}] */
export function wearing(player, worn) {
  const w = new Writer().byte(S_WEARING).uuid(player).short(worn.length);
  for (const x of worn) w.byte(x.kind).utf(x.hash).int(x.size).utf(clip(x.name, 64));
  return w.done();
}

export function part(type, hash, index, count, size, data) {
  return new Writer().byte(type).utf(hash).int(index).int(count).int(size).int(data.length).bytes(data).done();
}

/** A blob as messages of this type, in parts of this size (RELAY_PART from the relay). */
export function split(type, hash, data, partSize = RELAY_PART) {
  const count = Math.max(1, Math.ceil(data.length / partSize));
  const out = [];
  for (let i = 0; i < count; i++) out.push(part(type, hash, i, count, data.length, data.subarray(i * partSize, Math.min(data.length, (i + 1) * partSize))));
  return out;
}

/** PART or RELAY_PART, whichever cuts a blob of this size into this many parts (0 for neither), as NetProtocol.Assembler. */
export function partSize(size, count) {
  if (count === Math.max(1, Math.ceil(size / PART))) return PART;
  if (count === Math.max(1, Math.ceil(size / RELAY_PART))) return RELAY_PART;
  return 0;
}

export const need = (hash) => new Writer().byte(S_NEED).utf(hash).done();
export const notice = (text) => new Writer().byte(S_NOTICE).utf(clip(text, 400)).done();
export const challenge = (serverId, relayName) => new Writer().byte(R_CHALLENGE).int(RELAY_VERSION).utf(serverId).utf(relayName).done();
export const ready = () => Uint8Array.of(R_READY);
export const denied = (why) => new Writer().byte(R_DENIED).utf(why).done();

// test helpers: what the client sends
export const hello = (modVersion) => new Writer().byte(C_HELLO).int(NET_VERSION).utf(modVersion).done();
export const outfit = (hash, size) => new Writer().byte(C_OUTFIT).utf(hash).int(size).done();
export const fetchBlob = (hash) => new Writer().byte(C_FETCH).utf(hash).done();
export const login = (name, id, room, modVersion) =>
  new Writer().byte(R_LOGIN).int(RELAY_VERSION).utf(name).uuid(id).utf(room).utf(modVersion).done();

// ------------------------------------------------------------------ reading

export class Reader {
  constructor(bytes) { this.b = bytes; this.v = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength); this.at = 0; }
  need(n) { if (this.at + n > this.b.length) throw new Error("cut short"); }
  byte() { this.need(1); return this.v.getInt8(this.at++); }
  bool() { return this.byte() !== 0; }
  short() { this.need(2); const r = this.v.getUint16(this.at); this.at += 2; return r; }
  int() { this.need(4); const r = this.v.getInt32(this.at); this.at += 4; return r; }
  long() { this.need(8); const r = this.v.getBigInt64(this.at); this.at += 8; return r; }
  bytes(n) { this.need(n); const r = this.b.subarray(this.at, this.at + n); this.at += n; return r; }
  utf() {
    const n = this.short();
    const b = this.bytes(n);
    let s = "";
    for (let i = 0; i < b.length; ) {
      const c = b[i];
      if (c < 0x80) { s += String.fromCharCode(c); i += 1; }
      else if ((c & 0xe0) === 0xc0) { if (i + 1 >= b.length) throw new Error("bad utf"); s += String.fromCharCode(((c & 0x1f) << 6) | (b[i + 1] & 0x3f)); i += 2; }
      else if ((c & 0xf0) === 0xe0) { if (i + 2 >= b.length) throw new Error("bad utf"); s += String.fromCharCode(((c & 0x0f) << 12) | ((b[i + 1] & 0x3f) << 6) | (b[i + 2] & 0x3f)); i += 3; }
      else throw new Error("bad utf");
    }
    return s;
  }
  uuid() {
    const hex = (x) => BigInt.asUintN(64, x).toString(16).padStart(16, "0");
    const h = hex(this.long()) + hex(this.long());
    return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
  }
}

/** Reader past the type byte. */
export const body = (msg) => { const r = new Reader(msg); r.byte(); return r; };

export function readLogin(msg) {
  const r = body(msg);
  return { version: r.int(), name: r.utf(), id: r.uuid(), room: r.utf(), modVersion: r.utf() };
}
export function readOutfit(msg) { const r = body(msg); return { hash: r.utf(), size: r.int() }; }
export function readPart(msg) {
  const r = body(msg);
  const hash = r.utf(), index = r.int(), count = r.int(), size = r.int(), len = r.int();
  if (len < 0 || len > RELAY_PART) throw new Error("part too big");
  return { hash, index, count, size, data: r.bytes(len) };
}
export const readHash = (msg) => body(msg).utf();

// test helpers: what the relay sends
export function readWearing(msg) {
  const r = body(msg);
  const player = r.uuid(), n = r.short(), worn = [];
  for (let i = 0; i < n; i++) worn.push({ kind: r.byte(), hash: r.utf(), size: r.int(), name: r.utf() });
  return { player, worn };
}
export const readChallenge = (msg) => { const r = body(msg); return { version: r.int(), serverId: r.utf(), relayName: r.utf() }; };
export const readDenied = (msg) => body(msg).utf();
export const readNotice = (msg) => body(msg).utf();

// ------------------------------------------------------------------ manifests (Manifest.java)

export const MANIFEST_FORMAT = "rainium-outfit-2", MANIFEST_MAX_FILES = 256, MANIFEST_MAX_BYTES = 256 * 1024;

/** A player's outfit manifest: {layers, particles, files: [{name, hash, size}]}, or null if it isn't a valid one. */
export function parseManifest(bytes) {
  if (bytes.length === 0 || bytes.length > MANIFEST_MAX_BYTES || bytes[0] !== 0x7b) return null;
  let root;
  try { root = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes)); } catch (e) { return null; }
  if (!root || root.format !== MANIFEST_FORMAT || !root.config || typeof root.config !== "object" || Array.isArray(root.config)) return null;
  const files = [];
  const fs = root.files || {};
  if (typeof fs !== "object" || Array.isArray(fs)) return null;
  const names = Object.keys(fs);
  if (names.length > MANIFEST_MAX_FILES) return null;
  for (const name of names) {
    const f = fs[name];
    if (!safeName(name) || !f || !isHash(f.hash) || !Number.isInteger(f.size) || f.size < 0 || f.size > HARD_MAX_BLOB) return null;
    files.push({ name, hash: f.hash, size: f.size });
  }
  const layers = Array.isArray(root.config.layers) ? root.config.layers : [];
  return { layers: layers.length, particles: layers.some((l) => l && l.particles != null), files };
}

const safeName = (n) => n.length > 0 && n.length <= 128 && !n.includes("/") && !n.includes("\\") && n !== "." && n !== "..";

export const isHash = (s) => typeof s === "string" && /^[0-9a-f]{64}$/.test(s);
export const isRoom = (s) => typeof s === "string" && /^[0-9a-f]{32}$/.test(s);
export const isName = (s) => typeof s === "string" && /^[A-Za-z0-9_]{1,16}$/.test(s);
export const isZip = (d) => d.length >= 4 && d[0] === 0x50 && d[1] === 0x4b && d[2] === 3 && d[3] === 4;

export function hex(buf) {
  return [...new Uint8Array(buf)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/** Mojang's undashed id as a dashed UUID (or null). */
export function dashed(id) {
  if (typeof id !== "string" || !/^[0-9a-fA-F]{32}$/.test(id)) return null;
  const h = id.toLowerCase();
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}
