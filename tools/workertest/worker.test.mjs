// The relay Worker, offline: a fake Durable Object runtime (sockets with attachments, hibernation by
// rebuilding the Room between messages), D1 on node:sqlite with the real schema, and a fake Mojang.
// Run from the repository root, after printing the Java reference messages:
//   javac -d out src/main/java/io/github/raincandyfx/rainium/{NetProtocol,RelayProtocol,Manifest,Json,JsonWriter}.java tools/workertest/Vectors.java
//   java -cp out io.github.raincandyfx.rainium.Vectors > out/vectors.json
//   node tools/workertest/worker.test.mjs out/vectors.json

import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { createHash } from "node:crypto";
import * as P from "../../worker/src/protocol.js";

let fails = 0;
const check = (ok, what) => { console.log((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; };
const fromHex = (h) => Uint8Array.from(h.match(/../g) || [], (x) => parseInt(x, 16));
const same = (a, b) => a.length === b.length && a.every((x, i) => x === b[i]);

// ------------------------------------------------------------------ the protocol against Java's bytes

const V = Object.fromEntries(Object.entries(JSON.parse(readFileSync(process.argv[2] || "out/vectors.json", "utf8"))).map(([k, v]) => [k, fromHex(v)]));
const ALICE = "f81d4fae-7dec-11d0-a765-00a0c91e6bf6", H = "ab".repeat(32);
const ROOM = new TextDecoder().decode(V.room);
check(same(P.welcome("Rainium relay", 2048 * 1024), V.welcome), "welcome matches Java");
check(same(P.wearing(ALICE, [{ kind: 0, hash: H, size: 123456, name: "" }]), V.wearing), "wearing matches Java");
check(same(P.wearing(ALICE, []), V.wearing_none), "wearing nothing matches Java");
check(same(P.part(P.S_PART, H, 2, 5, 130000, Uint8Array.of(1, 2, 3, 255)), V.part), "part matches Java");
check(same(P.need(H), V.need), "need matches Java");
check(same(P.notice("Größe \u0000 日本 \u{1F308} ok"), V.notice), "notice (modified UTF-8) matches Java");
check(same(P.challenge("00ff00ff00ff00ff00ff", "Rainium relay"), V.challenge), "challenge matches Java");
check(same(P.ready(), V.ready) && same(P.denied("No."), V.denied), "ready and denied match Java");
const l = P.readLogin(V.login);
check(l.version === 1 && l.name === "Alice_01" && l.id === ALICE && l.room === ROOM && l.modVersion === "1.1.6", "reads Java's login");
check(same(P.login("Alice_01", ALICE, ROOM, "1.1.6"), V.login), "login matches Java");
check(P.readOutfit(V.outfit).hash === H && P.readOutfit(V.outfit).size === 70000, "reads Java's outfit");
check(P.readHash(V.fetch) === H, "reads Java's fetch");
const cp = P.readPart(V.c_part);
check(cp.hash === H && cp.index === 0 && cp.count === 1 && cp.size === 3 && same(cp.data, Uint8Array.of(9, 8, 7)), "reads Java's part");
check(same(P.hello("1.1.6"), V.hello) && same(P.outfit(H, 70000), V.outfit) && same(P.fetchBlob(H), V.fetch), "client messages match Java");
check(P.readNotice(V.notice) === "Größe \u0000 日本 \u{1F308} ok", "reads Java's modified UTF-8");
const rp1 = P.readPart(V.relay_part_1);
check(rp1.index === 1 && rp1.count === V.relay_parts[0] && rp1.count === 2 && P.partSize(rp1.size, rp1.count) === P.RELAY_PART && rp1.data.length === 300_000 - P.RELAY_PART, "reads Java's relay-sized parts");
const big = Uint8Array.from({ length: 300_000 }, (_, i) => (i * 31) & 255);
check(same(P.split(P.S_PART, rp1.hash, big)[1], V.relay_part_1), "relay-sized parts match Java");
const jm = P.parseManifest(V.manifest);
check(jm && jm.layers === 2 && jm.particles && jm.files.length === 1 && jm.files[0].name === "wings.json" && jm.files[0].hash === H && jm.files[0].size === 1234, "reads Java's manifest");
check(P.parseManifest(new TextEncoder().encode('{"format":"rainium-outfit-2","config":{},"files":{"../x":{"hash":"' + H + '","size":1}}}')) === null, "manifest with a path in a name refused");

// ------------------------------------------------------------------ a fake Durable Object runtime, and D1

class FakeSocket {
  constructor() { this.peer = null; this.inbox = []; this.closed = false; this.attachment = null; this.onServer = null; }
  send(m) {
    if (this.closed) throw new Error("closed");
    const data = typeof m === "string" ? m : new Uint8Array(m).slice();
    if (this.peer.onServer) this.peer.onServer(data); else this.peer.inbox.push(data);
  }
  close(code, reason) {
    if (this.closed) return;
    this.closed = true;
    if (this.peer && !this.peer.closed) { this.peer.closed = true; if (this.peer.onClose) this.peer.onClose(code, reason); }
  }
  serializeAttachment(a) { this.attachment = JSON.stringify(a); }
  deserializeAttachment() { return this.attachment == null ? null : JSON.parse(this.attachment); }
}
globalThis.WebSocketPair = class { constructor() { const a = new FakeSocket(), b = new FakeSocket(); a.peer = b; b.peer = a; this[0] = a; this[1] = b; } };
const RealResponse = globalThis.Response;
globalThis.Response = class {
  constructor(body, init = {}) { this.status = init.status || 200; this.webSocket = init.webSocket; this.bodyText = body; }
  static json(o) { return new RealResponse(JSON.stringify(o)); }
};

/** D1's API (prepare/bind/first/all/run) on node:sqlite, counting rows read and written like D1 bills them. */
function fakeD1() {
  const db = new DatabaseSync(":memory:");
  db.exec(readFileSync(new URL("../../worker/schema.sql", import.meta.url), "utf8"));
  const d1 = { db, writes: 0, queries: 0 };
  d1.prepare = (sql) => {
    let args = [];
    const st = { bind(...a) { args = a.map((x) => (x instanceof Uint8Array ? x : x)); return st; } };
    const exec = () => { d1.queries++; return db.prepare(sql); };
    st.first = async () => { const r = exec().get(...args); return r === undefined ? null : r; };
    st.all = async () => ({ results: exec().all(...args) });
    st.run = async () => { const r = exec().run(...args); d1.writes += Number(r.changes); return { meta: { changes: Number(r.changes) } }; };
    return st;
  };
  return d1;
}

function makeCtx() {
  const sockets = new Set();
  return {
    sockets,
    acceptWebSocket(ws) { sockets.add(ws); },
    getWebSockets() { return [...sockets].filter((s) => !s.closed); },
    storage: {},
  };
}

// a fake Mojang: hasJoined answers for whoever called joinServer with that serverId
const joined = new Map();
const accounts = { Alice: "f81d4fae7dec11d0a76500a0c91e6bf6", Bob: "0123456789abcdef0123456789abcdef", Carol: "fedcba9876543210fedcba9876543210" };
// answers as api/hasjoined.js does: Mojang's status, and the account's id when it's 200
globalThis.fetch = async (url) => {
  const u = new URL(url);
  const name = u.searchParams.get("username"), sid = u.searchParams.get("serverId");
  if (!accounts[name] || joined.get(sid) !== name) return new RealResponse(JSON.stringify({ status: 204, id: null }), { status: 200 });
  return new RealResponse(JSON.stringify({ status: 200, id: accounts[name], name }), { status: 200 });
};
const dashed = (id) => P.dashed(id);

const { Room } = await import("../../worker/src/room.js");
const workerModule = await import("../../worker/src/index.js");
const worker = workerModule.default;

const D1 = fakeD1();
const env = { SESSION_URL: "https://mojang.test/hasJoined", BLOBS: D1 };

/** One server's room. hibernate() rebuilds its Room object (memory gone, sockets and attachments kept). */
function makeRoom(roomId) {
  const r = { ctx: makeCtx(), id: roomId, pending: Promise.resolve() };
  r.obj = new Room(r.ctx, env);
  r.hibernate = () => { r.obj = new Room(r.ctx, env); };
  r.settle = async () => { for (let i = 0; i < 20; i++) { const p = r.pending; await p; if (p === r.pending) return; } };
  return r;
}

async function connect(r, address = "198.51.100.1") {
  const res = await r.obj.fetch(new Request("https://relay.test/room/" + r.id, { headers: { Upgrade: "websocket", "X-Rainium-Room": r.id, "CF-Connecting-IP": address } }));
  if (res.status !== 101) return { status: res.status };
  const client = res.webSocket, server = client.peer;
  server.onServer = (data) => { r.pending = r.pending.then(() => r.obj.webSocketMessage(server, typeof data === "string" ? data : data.buffer)); };
  server.onClose = (code, reason) => { r.pending = r.pending.then(() => r.obj.webSocketClose(server, code, reason)); };
  const c = { client, server, status: 101, send: (m) => client.send(m), close: () => client.close(1000, "bye") };
  c.take = async (type) => {
    await r.settle();
    const out = c.client.inbox.filter((m) => typeof m !== "string" && m[0] === type);
    c.client.inbox = c.client.inbox.filter((m) => !(typeof m !== "string" && m[0] === type));
    return out;
  };
  c.next = async (type) => (await c.take(type))[0] || null;
  return c;
}

async function signIn(r, c, name, id = dashed(accounts[name]), roomId = r.id, tellMojang = true) {
  const ch = await c.next(P.R_CHALLENGE);
  if (!ch) return null;
  const { serverId } = P.readChallenge(ch);
  if (tellMojang) joined.set(serverId, name);
  c.send(P.login(name, id, roomId, "test"));
  if (await c.next(P.R_READY)) return "ready";
  const d = await c.next(P.R_DENIED);
  return d ? P.readDenied(d) : "closed";
}

const sha = (d) => createHash("sha256").update(d).digest("hex");
function random(size, seed) {
  const b = new Uint8Array(size);
  let x = seed;
  for (let i = 0; i < size; i++) { x = (x * 1103515245 + 12345) >>> 0; b[i] = x >>> 24; }
  return b;
}

/** An outfit as the mod shares it: a manifest (Manifest.java's JSON) and its files, by hash. */
function outfit(layers, files) {
  const refs = {}, blobs = new Map();
  for (const [name, data] of Object.entries(files)) { const h = sha(data); refs[name] = { hash: h, size: data.length }; blobs.set(h, data); }
  const manifest = new TextEncoder().encode(JSON.stringify({ format: "rainium-outfit-2", config: { enabled: true, layers }, files: refs }));
  const hash = sha(manifest);
  blobs.set(hash, manifest);
  return { hash, manifest, blobs };
}

/** Announces an outfit and answers the relay's requests, in relay-sized parts; returns what it asked for. */
async function wear(c, o) {
  const asked = [];
  c.send(P.outfit(o.hash, o.manifest.length));
  for (let round = 0; round < 5; round++) {
    const now = (await c.take(P.S_NEED)).map(P.readHash).filter((h) => o.blobs.has(h));
    if (!now.length) break;
    asked.push(...now);
    for (const h of now) for (const m of P.split(P.C_PART, h, o.blobs.get(h))) c.send(m);
  }
  return asked;
}

/** Fetches a blob as the mod does. */
async function download(c, hash) {
  c.send(P.fetchBlob(hash));
  const parts = (await c.take(P.S_PART)).map(P.readPart).filter((p) => p.hash === hash);
  if (!parts.length) return null;
  const size = P.partSize(parts[0].size, parts[0].count), out = new Uint8Array(parts[0].size);
  for (const p of parts) out.set(p.data, p.index * size);
  return parts.length === parts[0].count ? out : null;
}

// ------------------------------------------------------------------ signing in

const R1 = makeRoom(ROOM);
const liar = await connect(R1);
check(liar.status === 101, "WebSocket accepted");
check((await signIn(R1, liar, "Alice", undefined, ROOM, false)) !== "ready" && liar.client.closed, "impostor refused (Mojang never heard from it)");
const swap = await connect(R1);
check((await signIn(R1, swap, "Bob", dashed(accounts.Alice))) !== "ready", "an account claiming someone else's UUID is refused");
const wrongRoom = await connect(R1);
check((await signIn(R1, wrongRoom, "Bob", undefined, "0".repeat(32))) !== "ready", "a login for another room is refused");

const alice = await connect(R1), bob = await connect(R1, "198.51.100.2");
check((await signIn(R1, alice, "Alice")) === "ready" && (await signIn(R1, bob, "Bob")) === "ready", "real accounts signed in");
const w = await alice.next(P.S_WELCOME);
check(w && same(w, V.welcome), "welcome is what a Rainium server in own mode sends");

// ------------------------------------------------------------------ sharing: each blob once, ever

const mesh = random(500_000, 1), cape = random(40_000, 2);
const look = outfit([{ label: "wings", mesh: "wings.json", texture: "cape.png" }], { "wings.json": mesh, "cape.png": cape });
R1.hibernate();
const asked = await wear(alice, look);
check(asked.length === 3 && asked[0] === look.hash, "the relay asks for the manifest, then its two files (after hibernating)");
const seen = (await bob.take(P.S_WEARING)).map(P.readWearing).find((x) => x.player === dashed(accounts.Alice) && x.worn.length);
check(seen && seen.worn[0].hash === look.hash && seen.worn[0].size === look.manifest.length + mesh.length + cape.length, "Bob sees what Alice wears");
R1.hibernate();
check(same(await download(bob, look.hash), look.manifest) && same(await download(bob, sha(mesh)), mesh), "Bob downloads her manifest and mesh in 240 KB parts (after hibernating)");
check((await download(bob, sha(mesh))) === null, "the same fetch again right away is ignored");
check((await download(bob, "cd".repeat(32))) === null, "a blob the relay doesn't have: nothing");

const tweaked = outfit([{ label: "wings", mesh: "wings.json", texture: "cape.png", scale: 1.2 }], { "wings.json": mesh, "cape.png": cape });
check(JSON.stringify(await wear(alice, tweaked)) === JSON.stringify([tweaked.hash]), "a settings change uploads only the manifest");
check((await wear(alice, look)).length === 0, "a look the relay has costs no upload");

// another server, another room: the files are already there
const R2 = makeRoom(P.hex(new Uint8Array(16).fill(7)));
const alice2 = await connect(R2, "198.51.100.1"), carol = await connect(R2, "198.51.100.3");
await signIn(R2, alice2, "Alice");
await signIn(R2, carol, "Carol");
const writesBefore = D1.writes;
check((await wear(alice2, look)).length === 0, "on another server, nothing is uploaded again");
check(D1.writes === writesBefore, "...and nothing is written to D1 (touched less than a day ago)");
check((await carol.take(P.S_WEARING)).map(P.readWearing).some((x) => x.player === dashed(accounts.Alice) && x.worn[0]?.hash === look.hash), "Carol, on the other server, sees it straight away");
check((await bob.take(P.S_WEARING)).map(P.readWearing).every((x) => x.player !== dashed(accounts.Carol)), "rooms don't hear each other");

// a room unloaded halfway through an upload carries on
const newCape = random(300_000, 3);
const look2 = outfit([{ label: "wings", mesh: "wings.json", texture: "cape.png" }], { "wings.json": mesh, "cape.png": newCape });
alice.send(P.outfit(look2.hash, look2.manifest.length));
for (const m of P.split(P.C_PART, look2.hash, look2.manifest)) alice.send(m);
const need2 = (await alice.take(P.S_NEED)).map(P.readHash);
check(need2.includes(sha(newCape)) && !need2.includes(sha(mesh)), "a changed picture: only that picture is asked for");
const capeParts = P.split(P.C_PART, sha(newCape), newCape);
alice.send(capeParts[0]);
await R1.settle();
R1.hibernate();
for (const m of P.split(P.C_PART, sha(newCape), newCape)) alice.send(m);
check((await bob.take(P.S_WEARING)).map(P.readWearing).some((x) => x.player === dashed(accounts.Alice) && x.worn[0]?.hash === look2.hash), "an upload interrupted by the room unloading still finishes");

// bad uploads
const fake = outfit([], { "x.png": random(1000, 9) });
alice.send(P.outfit(fake.hash, fake.manifest.length));
for (const m of P.split(P.C_PART, fake.hash, fake.manifest)) alice.send(m);
await alice.take(P.S_NEED);
const tampered = random(1000, 9); tampered[500] ^= 1;
for (const m of P.split(P.C_PART, sha(random(1000, 9)), tampered)) alice.send(m);
const fat = random(5000, 10);
for (const m of P.split(P.C_PART, sha(fat), fat)) alice.send(m);
await R1.settle();
const kept = D1.db.prepare("SELECT COUNT(*) AS n FROM blobs WHERE hash IN (?, ?)").get(sha(tampered), sha(fat)).n;
check(kept === 0 && !(await bob.take(P.S_WEARING)).map(P.readWearing).some((x) => x.player === dashed(accounts.Alice) && x.worn.length), "bytes that don't match their hash, or that nobody asked for, aren't kept");
alice.send(P.outfit("ee".repeat(32), 300 * 1024));
check((await alice.take(P.S_NOTICE)).length === 1 && (await alice.take(P.S_NEED)).length === 0, "a manifest over 256 KB: told, not asked for it");
const huge = outfit([], { "big.png": random(1_950_000, 11) });
alice.send(P.outfit(huge.hash, huge.manifest.length));
for (const m of P.split(P.C_PART, huge.hash, huge.manifest)) alice.send(m);
check((await alice.take(P.S_NOTICE)).length === 1 && !(await alice.take(P.S_NEED)).map(P.readHash).includes(sha(random(1_950_000, 11))), "a file over 1.9 MB: told, not asked for it");
await wear(alice, look);

// admin messages and junk
alice.send(Uint8Array.of(P.C_ADMIN_OPEN));
alice.send(Uint8Array.of(77, 1, 2));
await R1.settle();
check(!alice.client.closed && alice.client.inbox.every((m) => typeof m === "string" || m[0] !== 6), "no admin panel; junk ignored");

// signing in again replaces the older connection quietly
const aliceAgain = await connect(R1);
await signIn(R1, aliceAgain, "Alice");
check(alice.client.closed, "signing in again closes the older connection");
check(!(await bob.take(P.S_WEARING)).map(P.readWearing).some((x) => x.player === dashed(accounts.Alice) && x.worn.length === 0), "...without telling others she left");
check((await wear(aliceAgain, look)).length === 0, "...and her look is shared again without uploading anything");

// leaving
aliceAgain.close();
check((await bob.take(P.S_WEARING)).map(P.readWearing).some((x) => x.player === dashed(accounts.Alice) && x.worn.length === 0), "leaving clears what you wore for the others");

// limits
const many = [];
for (let i = 0; i < 9; i++) many.push(await connect(R1, "203.0.113.50"));
check(many.slice(0, 8).every((c) => c.status === 101) && many[8].status === 429, "at most 8 connections from one address");
const bigMsg = await connect(R1, "192.0.2.9");
await signIn(R1, bigMsg, "Carol");
bigMsg.send(new Uint8Array(P.MAX_MESSAGE + 1));
await R1.settle();
check(bigMsg.client.closed, "an oversized message closes the connection");

// the daily tidy: a month unused goes; the database is kept under 400 MB
const total = () => D1.db.prepare("SELECT COUNT(*) AS n FROM blobs").get().n;
const before = total();
D1.db.prepare("UPDATE blobs SET used = 0 WHERE hash = ?").run(sha(newCape));
await workerModule.tidy(D1, Date.now());
check(total() === before - 1 && !D1.db.prepare("SELECT 1 FROM blobs WHERE hash = ?").get(sha(newCape)), "the daily tidy drops what nobody wore for a month");

// the Worker's router
const routed = [];
const fakeEnv = { ROOMS: { idFromName: (n) => n, get: (id) => ({ fetch: async (req) => { routed.push([id, req.headers.get("X-Rainium-Room")]); return new Response(null, { status: 101 }); } }) } };
await worker.fetch(new Request("https://relay.test/room/" + ROOM, { headers: { Upgrade: "websocket" } }), fakeEnv);
check(routed.length === 1 && routed[0][0] === ROOM && routed[0][1] === ROOM, "router sends /room/<room> to that room's object");
const nope = await worker.fetch(new Request("https://relay.test/room/" + ROOM), fakeEnv);
const badPath = await worker.fetch(new Request("https://relay.test/room/xyz", { headers: { Upgrade: "websocket" } }), fakeEnv);
check(nope.status === 426 && badPath.status === 200 && routed.length === 1, "non-WebSocket and bad rooms aren't routed");

console.log(`D1: ${D1.queries} queries, ${D1.writes} rows written for the whole run`);
console.log(fails === 0 ? "ALL PASSED" : fails + " FAILED");
process.exit(fails === 0 ? 0 : 1);
