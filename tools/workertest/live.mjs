// Tests a deployed relay over the internet, as two players would use it (no game involved).
//   node tools/workertest/live.mjs signin <wss url>   the real relay: someone Mojang never heard of is refused
//   node tools/workertest/live.mjs files  <wss url>   a copy with sign-in off: send files to yourself and back
// Run by .github/workflows/relay-live-test.yml.

import { createHash, randomBytes } from "node:crypto";
import * as P from "../../worker/src/protocol.js";

const [mode, base] = process.argv.slice(2);
let fails = 0;
const check = (ok, what) => { console.log((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; };
const sha = (d) => createHash("sha256").update(d).digest("hex");
const same = (a, b) => a && b && a.length === b.length && a.every((x, i) => x === b[i]);
const uuid = () => { const h = randomBytes(16).toString("hex"); return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`; };

/** A player's connection: messages kept in arrival order, waited for by type. */
async function connect(room) {
  const ws = new WebSocket(`${base.replace(/\/+$/, "")}/room/${room}`);
  ws.binaryType = "arraybuffer";
  const c = { ws, inbox: [], closed: false, waiters: [] };
  ws.onmessage = (e) => { if (typeof e.data !== "string") { c.inbox.push(new Uint8Array(e.data)); c.waiters.splice(0).forEach((f) => f()); } };
  ws.onclose = () => { c.closed = true; c.waiters.splice(0).forEach((f) => f()); };
  await new Promise((ok, bad) => { ws.onopen = ok; ws.onerror = () => bad(new Error("could not connect to " + base)); });
  c.send = (m) => ws.send(m);
  /** Every message of these types that arrives within ms (or until `until` says stop). */
  c.collect = async (types, ms, until = () => false) => {
    const end = Date.now() + ms, out = [];
    while (Date.now() < end) {
      for (let i = 0; i < c.inbox.length; ) { if (types.includes(c.inbox[i][0])) out.push(c.inbox.splice(i, 1)[0]); else i++; }
      if (until(out) || c.closed) break;
      await new Promise((r) => { c.waiters.push(r); setTimeout(r, 250); });
    }
    return out;
  };
  c.next = async (type, ms = 10000) => (await c.collect([type], ms, (o) => o.length > 0))[0] || null;
  return c;
}

async function signIn(c, name, id, room) {
  const ch = await c.next(P.R_CHALLENGE);
  if (!ch) return "no challenge";
  c.send(P.login(name, id, room, "live-test"));
  const r = await c.collect([P.R_READY, P.R_DENIED], 15000, (o) => o.length > 0);
  if (!r.length) return c.closed ? "closed" : "no answer";
  return r[0][0] === P.R_READY ? "ready" : "denied: " + P.readDenied(r[0]);
}

function outfit(layers, files) {
  const refs = {}, blobs = new Map();
  for (const [name, data] of Object.entries(files)) { const h = sha(data); refs[name] = { hash: h, size: data.length }; blobs.set(h, data); }
  const manifest = new TextEncoder().encode(JSON.stringify({ format: "rainium-outfit-2", config: { enabled: true, layers }, files: refs }));
  blobs.set(sha(manifest), manifest);
  return { hash: sha(manifest), manifest, blobs };
}

/** Announces an outfit and uploads whatever the relay asks for; returns what it asked for. */
async function wear(c, o) {
  const asked = [];
  c.send(P.outfit(o.hash, o.manifest.length));
  for (let round = 0; round < 4; round++) {
    const now = (await c.collect([P.S_NEED], 6000, (x) => x.length > 0)).map(P.readHash).filter((h) => o.blobs.has(h) && !asked.includes(h));
    if (!now.length) break;
    asked.push(...now);
    for (const h of now) for (const m of P.split(P.C_PART, h, o.blobs.get(h))) c.send(m);
  }
  return asked;
}

async function download(c, hash) {
  c.send(P.fetchBlob(hash));
  const parts = (await c.collect([P.S_PART], 20000, (o) => {
    const mine = o.map(P.readPart).filter((p) => p.hash === hash);
    return mine.length > 0 && mine.length === mine[0].count;
  })).map(P.readPart).filter((p) => p.hash === hash);
  if (!parts.length || parts.length !== parts[0].count) return null;
  const size = P.partSize(parts[0].size, parts[0].count), out = new Uint8Array(parts[0].size);
  for (const p of parts) out.set(p.data, p.index * size);
  return out;
}

const wornBy = async (c, id, ms = 15000) =>
  (await c.collect([P.S_WEARING], ms, (o) => o.map(P.readWearing).some((w) => w.player === id && w.worn.length))).map(P.readWearing).find((w) => w.player === id && w.worn.length);

if (mode === "signin") {
  const room = randomBytes(16).toString("hex");
  const t0 = Date.now();
  const c = await connect(room);
  const r = await signIn(c, "RainiumLiveTest", uuid(), room);
  // Mojang must have actually answered (204: never heard of it), not blocked the relay or failed
  check(r.startsWith("denied") && r.includes("Mojang didn't confirm"), `the real relay asked Mojang, who never heard of this account (${r}, ${Date.now() - t0} ms)`);
  c.ws.close();
} else if (mode === "files") {
  const room = randomBytes(16).toString("hex"), room2 = randomBytes(16).toString("hex");
  const A = uuid(), B = uuid();
  let t = Date.now();
  const alice = await connect(room), bob = await connect(room);
  check((await signIn(alice, "LiveAlice", A, room)) === "ready" && (await signIn(bob, "LiveBob", B, room)) === "ready", `two players in one room (${Date.now() - t} ms)`);
  check(!!(await alice.next(P.S_WELCOME)), "welcome received");

  // fresh random files, so nothing is in the store yet: a 600 KB "mesh" (3 parts) and a 50 KB "picture"
  const mesh = new Uint8Array(randomBytes(600_000)), cape = new Uint8Array(randomBytes(50_000));
  const look = outfit([{ label: "wings", mesh: "wings.json", texture: "cape.png" }], { "wings.json": mesh, "cape.png": cape });
  t = Date.now();
  const asked = await wear(alice, look);
  check(asked.length === 3 && asked[0] === look.hash, `upload: the relay asked for the manifest and both files (${asked.length} blobs, ${Date.now() - t} ms)`);
  const seen = await wornBy(bob, A);
  check(seen && seen.worn[0].hash === look.hash, `Bob is told what Alice wears (${Date.now() - t} ms after she started)`);
  t = Date.now();
  const gotM = await download(bob, look.hash), gotMesh = await download(bob, sha(mesh)), gotCape = await download(bob, sha(cape));
  check(same(gotM, look.manifest) && same(gotMesh, mesh) && same(gotCape, cape), `download: manifest, 600 KB mesh and 50 KB picture arrive byte for byte (${Date.now() - t} ms)`);

  const tweaked = outfit([{ label: "wings", mesh: "wings.json", texture: "cape.png", scale: 1.5 }], { "wings.json": mesh, "cape.png": cape });
  const asked2 = await wear(alice, tweaked);
  check(asked2.length === 1 && asked2[0] === tweaked.hash, "a settings change: only the small manifest is uploaded");
  check((await wear(alice, look)).length === 0, "the earlier look again: nothing uploaded");

  // another server: the files are already in the shared store
  const carol = await connect(room2), alice2 = await connect(room2);
  const C = uuid();
  await signIn(carol, "LiveCarol", C, room2);
  await signIn(alice2, "LiveAlice", A, room2);
  t = Date.now();
  check((await wear(alice2, look)).length === 0, "on another server: nothing uploaded again");
  const seen2 = await wornBy(carol, A);
  check(seen2 && seen2.worn[0].hash === look.hash, `...and Carol there sees it straight away (${Date.now() - t} ms)`);
  check(same(await download(carol, sha(mesh)), mesh), "...and downloads the mesh from the shared store");
  check((await bob.collect([P.S_WEARING], 2000)).map(P.readWearing).every((w) => w.player !== C), "rooms stay apart");

  alice.ws.close();
  const gone = await bob.collect([P.S_WEARING], 10000, (o) => o.map(P.readWearing).some((w) => w.player === A && !w.worn.length));
  check(gone.map(P.readWearing).some((w) => w.player === A && !w.worn.length), "when Alice leaves, Bob is told");
  for (const c of [bob, carol, alice2]) c.ws.close();
} else {
  console.log("usage: live.mjs signin|files <wss url>");
  process.exit(2);
}
console.log(fails === 0 ? "ALL PASSED" : fails + " FAILED");
process.exit(fails === 0 ? 0 : 1);
