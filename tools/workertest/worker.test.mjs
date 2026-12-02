// The relay Worker, offline: a fake Durable Object runtime (sockets with attachments, SQLite through
// node:sqlite, hibernation by rebuilding the Room between messages) and a fake Mojang session server.
// Run from the repository root, after printing the Java reference messages:
//   javac -d out src/main/java/io/github/raincandyfx/rainium/{NetProtocol,RelayProtocol}.java tools/workertest/Vectors.java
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

// ------------------------------------------------------------------ a fake Durable Object runtime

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

function makeCtx() {
  const db = new DatabaseSync(":memory:");
  const sockets = new Set();
  const ctx = {
    sockets,
    alarm: null,
    acceptWebSocket(ws) { sockets.add(ws); },
    getWebSockets() { return [...sockets].filter((s) => !s.closed); },
    setWebSocketAutoResponse() {},
    storage: {
      sql: {
        exec(q, ...b) {
          const st = db.prepare(q);
          const rows = /^\s*SELECT/i.test(q) ? st.all(...b) : (st.run(...b), []);
          return { toArray: () => rows };
        },
      },
      async setAlarm(t) { ctx.alarm = t; },
      async deleteAlarm() { ctx.alarm = null; },
      async deleteAll() { db.exec("DELETE FROM blobs"); ctx.wiped = true; },
    },
  };
  return ctx;
}

// a fake Mojang: hasJoined answers for whoever called joinServer with that serverId
const joined = new Map();
const accounts = { Alice: "f81d4fae7dec11d0a76500a0c91e6bf6", Bob: "0123456789abcdef0123456789abcdef", Carol: "fedcba9876543210fedcba9876543210" };
globalThis.fetch = async (url) => {
  const u = new URL(url);
  const name = u.searchParams.get("username"), sid = u.searchParams.get("serverId");
  if (!accounts[name] || joined.get(sid) !== name) return new RealResponse(null, { status: 204 });
  return new RealResponse(JSON.stringify({ id: accounts[name], name }), { status: 200 });
};
const dashed = (id) => P.dashed(id);

const { Room } = await import("../../worker/src/room.js");
const worker = (await import("../../worker/src/index.js")).default;

// the server side's events go to the Room; hibernation: a fresh Room each time
const ctx = makeCtx();
const env = { SESSION_URL: "https://mojang.test/hasJoined" };
let room = new Room(ctx, env);
let pending = Promise.resolve();
const hibernate = () => { room = new Room(ctx, env); };

async function connect(address = "198.51.100.1", roomId = ROOM) {
  const res = await room.fetch(new Request("https://relay.test/room/" + roomId, { headers: { Upgrade: "websocket", "X-Rainium-Room": roomId, "CF-Connecting-IP": address } }));
  if (res.status !== 101) return { status: res.status };
  const client = res.webSocket, server = client.peer;
  server.onServer = (data) => { pending = pending.then(() => room.webSocketMessage(server, typeof data === "string" ? data : data.buffer)); };
  server.onClose = (code, reason) => { pending = pending.then(() => room.webSocketClose(server, code, reason)); };
  const c = { client, server, status: 101, send: (m) => client.send(m), close: () => client.close(1000, "bye") };
  c.next = async (type) => {
    await pending;
    const i = c.client.inbox.findIndex((m) => typeof m !== "string" && m[0] === type);
    return i < 0 ? null : c.client.inbox.splice(i, 1)[0];
  };
  c.all = async (type) => { await pending; const out = c.client.inbox.filter((m) => typeof m !== "string" && m[0] === type); c.client.inbox = c.client.inbox.filter((m) => !(typeof m !== "string" && m[0] === type)); return out; };
  return c;
}

async function signIn(c, name, id = dashed(accounts[name]), roomId = ROOM, tellMojang = true) {
  const ch = await c.next(P.R_CHALLENGE);
  if (!ch) return null;
  const { serverId } = P.readChallenge(ch);
  if (tellMojang) joined.set(serverId, name);
  c.send(P.login(name, id, roomId, "test"));
  await pending;
  return (await c.next(P.R_READY)) ? "ready" : (await c.next(P.R_DENIED)) ? P.readDenied(c.client.inbox.length ? c.client.inbox[0] : P.denied("?")) || "denied" : null;
}

function zip(size, seed) {
  const b = new Uint8Array(size);
  let x = seed;
  for (let i = 0; i < size; i++) { x = (x * 1103515245 + 12345) >>> 0; b[i] = x >>> 24; }
  b.set([0x50, 0x4b, 3, 4], 0);
  return b;
}
const sha = (d) => createHash("sha256").update(d).digest("hex");
const parts = (hash, data) => {
  const out = [], count = Math.max(1, Math.ceil(data.length / P.PART));
  for (let i = 0; i < count; i++) out.push(P.part(P.C_PART, hash, i, count, data.length, data.subarray(i * P.PART, Math.min(data.length, (i + 1) * P.PART))));
  return out;
};

// ------------------------------------------------------------------ the room

const liar = await connect();
check(liar.status === 101, "WebSocket accepted");
check((await signIn(liar, "Alice", undefined, ROOM, false)) !== "ready" && liar.client.closed, "impostor refused (Mojang never heard from it)");
const swap = await connect();
check((await signIn(swap, "Bob", dashed(accounts.Alice))) !== "ready", "an account claiming someone else's UUID is refused");
const wrongRoom = await connect();
check((await signIn(wrongRoom, "Bob", undefined, "0".repeat(32))) !== "ready", "a login for another room is refused");

const alice = await connect(), bob = await connect("198.51.100.2");
check((await signIn(alice, "Alice")) === "ready" && (await signIn(bob, "Bob")) === "ready", "real accounts signed in");
const w = await alice.next(P.S_WELCOME);
check(w && same(w, V.welcome), "welcome is what a Rainium server in own mode sends");

hibernate();
const outfit = zip(70_000, 3), h = sha(outfit);
alice.send(P.hello("test"));
alice.send(P.outfit(h, outfit.length));
const need = await alice.next(P.S_NEED);
check(need && P.readHash(need) === h, "relay asks for the outfit (after hibernating)");
for (const m of parts(h, outfit)) alice.send(m);
await pending;
const seen = (await bob.all(P.S_WEARING)).map(P.readWearing).find((x) => x.player === dashed(accounts.Alice) && x.worn.length);
check(seen && seen.worn[0].hash === h && seen.worn[0].kind === 0 && seen.worn[0].size === outfit.length, "Bob sees what Alice wears");

hibernate();
bob.send(P.fetchBlob(h));
const got = await bob.all(P.S_PART);
const back = new Uint8Array(outfit.length);
for (const m of got) { const p = P.readPart(m); back.set(p.data, p.index * P.PART); }
check(got.length === 3 && same(back, outfit), "Bob downloads Alice's outfit intact (after hibernating)");
bob.send(P.fetchBlob(h));
check((await bob.all(P.S_PART)).length === 0, "the same fetch again right away is ignored");
bob.send(P.fetchBlob("cd".repeat(32)));
check((await bob.all(P.S_PART)).length === 0, "only outfits someone wears can be fetched");

// a newcomer is told what's worn; the same outfit later needs no upload
const carol = await connect("198.51.100.3");
await signIn(carol, "Carol");
const told = (await carol.all(P.S_WEARING)).map(P.readWearing);
check(told.some((x) => x.player === dashed(accounts.Alice) && x.worn[0]?.hash === h), "a newcomer hears what others wear");
carol.send(P.outfit(h, outfit.length));
check(!(await carol.next(P.S_NEED)), "an outfit the room has isn't uploaded again");

// a bad upload: right size, wrong bytes
const fake = zip(1000, 9), fh = sha(fake);
bob.send(P.outfit(fh, fake.length));
await bob.next(P.S_NEED);
const tampered = fake.slice(); tampered[500] ^= 1;
for (const m of parts(fh, tampered)) bob.send(m);
await pending;
check(!(await alice.all(P.S_WEARING)).map(P.readWearing).some((x) => x.player === dashed(accounts.Bob) && x.worn.length), "an upload that doesn't match its hash is dropped");

// too big
bob.send(P.outfit("ee".repeat(32), 3 << 20));
check(!!(await bob.next(P.S_NOTICE)) && !(await bob.next(P.S_NEED)), "too big: told, not asked for it");

// admin messages and junk
alice.send(Uint8Array.of(P.C_ADMIN_OPEN));
alice.send(Uint8Array.of(77, 1, 2));
await pending;
check(!alice.client.closed && alice.client.inbox.every((m) => typeof m === "string" || m[0] !== 6), "no admin panel; junk ignored");

// another room doesn't see this one
const room2 = new Room(makeCtx(), env);
check(room2.players().length === 0, "rooms are separate objects");

// signing in again replaces the older connection quietly
const alice2 = await connect();
await signIn(alice2, "Alice");
check(alice.client.closed, "signing in again closes the older connection");
check(!(await bob.all(P.S_WEARING)).map(P.readWearing).some((x) => x.player === dashed(accounts.Alice) && x.worn.length === 0), "...without telling others she left");

// leaving
alice2.close();
await pending;
const cleared = (await bob.all(P.S_WEARING)).map(P.readWearing);
check(cleared.length === 0, "Alice's second connection wore nothing, so nothing to clear");
carol.close();
await pending;
check((await bob.all(P.S_WEARING)).map(P.readWearing).some((x) => x.player === dashed(accounts.Carol) && x.worn.length === 0), "leaving clears what you wore for the others");

// limits: too many from one address
const many = [];
for (let i = 0; i < 9; i++) many.push(await connect("203.0.113.50"));
check(many.slice(0, 8).every((c) => c.status === 101) && many[8].status === 429, "at most 8 connections from one address");

// oversized message
const big = await connect("192.0.2.9");
await signIn(big, "Bob");
big.send(new Uint8Array(P.MAX_MESSAGE + 1));
await pending;
check(big.client.closed, "an oversized message closes the connection");

// everyone leaves: the room forgets its outfits after an hour
for (const c of [bob, big, ...many]) if (c.client) c.close();
await pending;
check(ctx.alarm !== null && ctx.alarm > Date.now() + 50 * 60 * 1000, "an empty room sets an alarm an hour out");
await room.alarm();
check(ctx.wiped === true, "...and is wiped when it fires with nobody back");

// the Worker's router
const routed = [];
const fakeEnv = { ROOMS: { idFromName: (n) => n, get: (id) => ({ fetch: async (req) => { routed.push([id, req.headers.get("X-Rainium-Room")]); return new Response(null, { status: 101 }); } }) } };
await worker.fetch(new Request("https://relay.test/room/" + ROOM, { headers: { Upgrade: "websocket" } }), fakeEnv);
check(routed.length === 1 && routed[0][0] === ROOM && routed[0][1] === ROOM, "router sends /room/<room> to that room's object");
const nope = await worker.fetch(new Request("https://relay.test/room/" + ROOM), fakeEnv);
const badPath = await worker.fetch(new Request("https://relay.test/room/xyz", { headers: { Upgrade: "websocket" } }), fakeEnv);
check(nope.status === 426 && badPath.status === 200 && routed.length === 1, "non-WebSocket and bad rooms aren't routed");

console.log(fails === 0 ? "ALL PASSED" : fails + " FAILED");
process.exit(fails === 0 ? 0 : 1);
