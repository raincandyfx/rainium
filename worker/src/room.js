// One Minecraft server's room on the Rainium relay: a Durable Object holding the WebSockets of the players
// with Rainium on that server. It speaks NetProtocol like a Rainium server in "own" mode, so the mod's
// ServerLink needs nothing special.
//
// Files are never kept by a room: every blob (an outfit's manifest, or one of its meshes or pictures) is
// stored once, by hash, in the relay's D1 database, shared by every room. A player uploads each file once,
// ever, whichever servers they play on, and a look that only changes settings uploads only its manifest.
//
// Hibernation: the sockets are accepted with ctx.acceptWebSocket, so an idle room costs nothing and may be
// unloaded between messages. Everything about a player lives in the socket's attachment; what's missing
// from an upload is kept in memory and worked out again from D1 if the room was unloaded meanwhile.

import * as P from "./protocol.js";

const RELAY_NAME = "Rainium relay";
const MAX_OUTFIT = 2048 * 1024;           // the manifest and all its files together
const MAX_FILE = 1_900_000;               // one blob is one D1 row (at most 2,000,000 bytes)
const UPLOAD_BYTES_PER_10_MIN = 8 << 20;  // per player
const MAX_PER_ADDRESS = 8;
const MAX_PLAYERS = 300;
const SIGN_IN_SECONDS = 20;
const DAY = 24 * 60 * 60 * 1000;
// Mojang's session server blocks Cloudflare Workers, so the relay asks it through the Rainium site
// (api/hasjoined.js on Vercel), which answers {status: Mojang's status, id: the account's id}.
const SESSION = "https://rainium.vercel.app/api/hasjoined";

export class Room {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.env = env;
    this.db = env.BLOBS;
    this.uploads = new Map();   // socket key -> {missing: Map hash -> size, manifest, parts: Map hash -> assembly}
    this.fetched = new Map();   // socket key + hash -> when it was last sent (one per 20 seconds)
  }

  // ------------------------------------------------------------------ a player connects

  async fetch(request) {
    const room = request.headers.get("X-Rainium-Room") || "";
    if (request.headers.get("Upgrade") !== "websocket" || !P.isRoom(room)) return new Response("expected a WebSocket", { status: 426 });
    const address = request.headers.get("CF-Connecting-IP") || "";
    const now = Date.now();
    const sockets = this.ctx.getWebSockets();
    let fromHere = 0;
    for (const ws of sockets) {
      const a = att(ws);
      if (!a) continue;
      if (a.phase !== "in" && now - a.since > SIGN_IN_SECONDS * 1000) { close(ws, 1008, "sign-in took too long"); continue; }
      if (a.address === address) fromHere++;
    }
    if (fromHere >= MAX_PER_ADDRESS || sockets.length >= MAX_PLAYERS) return new Response("too many connections", { status: 429 });

    const pair = new WebSocketPair();
    const [client, server] = [pair[0], pair[1]];
    this.ctx.acceptWebSocket(server);
    const serverId = P.hex(crypto.getRandomValues(new Uint8Array(10)));
    setAtt(server, { phase: "challenge", key: P.hex(crypto.getRandomValues(new Uint8Array(8))), room, address, serverId, since: now });
    server.send(P.challenge(serverId, RELAY_NAME));
    return new Response(null, { status: 101, webSocket: client });
  }

  // ------------------------------------------------------------------ messages

  async webSocketMessage(ws, message) {
    if (typeof message === "string") return;
    const msg = new Uint8Array(message);
    if (msg.length === 0 || msg.length > P.MAX_MESSAGE) { close(ws, 1009, "message too big"); return; }
    const a = att(ws);
    if (!a) return;
    try {
      if (a.phase === "challenge") return await this.signIn(ws, a, msg);
      if (a.phase !== "in") return;
      switch (msg[0]) {
        case P.C_OUTFIT: return await this.outfit(ws, a, P.readOutfit(msg));
        case P.C_PART: return await this.uploadPart(ws, a, P.readPart(msg));
        case P.C_FETCH: return await this.fetchBlob(ws, a, P.readHash(msg));
        default: return;   // a relay room has no admin panel
      }
    } catch (e) {
      // a message we don't understand is skipped
    }
  }

  async webSocketClose(ws, code, reason) { this.gone(ws); close(ws, 1000, "bye"); }
  async webSocketError(ws, error) { this.gone(ws); }

  // ------------------------------------------------------------------ signing in (like a Minecraft server)

  async signIn(ws, a, msg) {
    if (msg[0] !== P.R_LOGIN) return close(ws, 1008, "sign in first");
    const l = P.readLogin(msg);
    a.phase = "checking";
    setAtt(ws, a);
    const why = await this.check(l, a);
    if (why) {
      ws.send(P.denied(why));
      return close(ws, 1008, "refused");
    }
    // the same account signed in again (a reconnect): the older connection goes quietly
    for (const other of this.players()) {
      if (other.a.id === l.id && other.ws !== ws) { setAtt(other.ws, { ...other.a, phase: "replaced" }); close(other.ws, 1000, "signed in again"); }
    }
    Object.assign(a, { phase: "in", name: l.name, id: l.id, own: "", ownSize: 0, ready: false, upBytes: 0, upSince: 0 });
    setAtt(ws, a);
    ws.send(P.ready());
    ws.send(P.welcome(RELAY_NAME, MAX_OUTFIT));
    for (const o of this.players()) if (o.ws !== ws && o.a.ready && o.a.own) ws.send(P.wearing(o.a.id, worn(o.a)));
  }

  /** Null when the player may join, or why not. */
  async check(l, a) {
    if (l.version !== P.RELAY_VERSION) return "This relay runs a different version of Rainium's relay. Update Rainium to use it.";
    if (!P.isName(l.name) || l.room !== a.room) return "That sign-in doesn't look right.";
    if (this.env.NO_AUTH === "1") return null;   // local testing only
    const url = `${this.env.SESSION_URL || SESSION}?username=${encodeURIComponent(l.name)}&serverId=${encodeURIComponent(a.serverId)}`;
    let j;
    try {
      const r = await fetch(url);
      j = await r.json();
    } catch (e) {
      return "Couldn't reach Mojang to confirm your account. Try again in a moment.";
    }
    if (!j || typeof j.status !== "number") return "Couldn't reach Mojang to confirm your account. Try again in a moment.";
    if (j.status === 204) return "Mojang didn't confirm this sign-in (offline accounts can't use the relay).";
    if (j.status !== 200) return `Couldn't confirm your account: Mojang answered ${j.status}. Try again in a moment.`;
    if (P.dashed(j.id) !== l.id.toLowerCase()) return "That account doesn't match who you signed in as.";
    return null;
  }

  // ------------------------------------------------------------------ outfits: each blob uploaded once, ever

  async outfit(ws, a, o) {
    const hash = o.hash;
    if (hash !== "" && !P.isHash(hash)) return;
    this.uploads.delete(a.key);
    const was = a.ready && a.own;
    Object.assign(a, { own: hash, ownSize: Math.max(0, o.size), ready: false });
    setAtt(ws, a);
    if (was) this.broadcast(P.wearing(a.id, []));
    if (hash === "") return;
    if (o.size > P.MANIFEST_MAX_BYTES) return this.tooBig(ws, o.size);
    const row = await this.db.prepare("SELECT data FROM blobs WHERE hash = ?").bind(hash).first();
    if (row) return await this.manifestHere(ws, a, bytesOf(row.data));
    this.upload(a).missing.set(hash, P.MANIFEST_MAX_BYTES);
    this.need(ws, a, [hash], o.size);
  }

  /** The player's manifest is stored: ask for the files it lists that aren't, or share it when all are. */
  async manifestHere(ws, a, bytes) {
    const m = P.parseManifest(bytes);
    if (!m) { ws.send(P.notice("Your cosmetics couldn't be read by the relay, so others won't see them.")); return; }
    const total = bytes.length + m.files.reduce((n, f) => n + f.size, 0);
    a.ownSize = total;
    setAtt(ws, a);
    if (total > MAX_OUTFIT) return this.tooBig(ws, total);
    if (m.files.some((f) => f.size > MAX_FILE)) {
      ws.send(P.notice(`One of your files is over ${Math.floor(MAX_FILE / 1000)} KB, the most the relay keeps, so others won't see your cosmetics here.`));
      return;
    }
    const have = await this.stored([a.own, ...m.files.map((f) => f.hash)]);
    await this.touch([...have]);
    const u = this.upload(a);
    u.manifest = m;
    u.missing = new Map(m.files.filter((f) => !have.has(f.hash)).map((f) => [f.hash, f.size]));
    if (u.missing.size === 0) return this.share(ws, a);
    this.need(ws, a, [...u.missing.keys()], [...u.missing.values()].reduce((n, s) => n + s, 0));
  }

  /** Asks the player for blobs the relay doesn't have, within their upload allowance. */
  need(ws, a, hashes, bytes) {
    const now = Date.now();
    if (now - a.upSince > 10 * 60 * 1000) { a.upSince = now; a.upBytes = 0; }
    if (a.upBytes + bytes > UPLOAD_BYTES_PER_10_MIN) {
      setAtt(ws, a);
      ws.send(P.notice("You changed your cosmetics a lot just now. Others will see the new look in a few minutes."));
      return;
    }
    a.upBytes += bytes;
    setAtt(ws, a);
    for (const h of hashes) ws.send(P.need(h));
  }

  async uploadPart(ws, a, p) {
    let u = this.uploads.get(a.key);
    if (!u || !u.missing.has(p.hash)) u = await this.recover(a);   // the room may have been unloaded mid-upload
    if (!u || !u.missing.has(p.hash)) return;
    const allowed = u.missing.get(p.hash);
    if (p.size > allowed || p.size > MAX_FILE) return;
    const size = P.partSize(p.size, p.count);
    if (size === 0 || p.index < 0 || p.index >= p.count) return;
    const expect = Math.min(size, p.size - p.index * size);
    if (p.data.length !== expect) return;
    let b = u.parts.get(p.hash);
    if (!b || b.data.length !== p.size) { b = { data: new Uint8Array(p.size), got: new Uint8Array(p.count), left: p.count }; u.parts.set(p.hash, b); }
    if (b.got[p.index]) return;
    b.got[p.index] = 1;
    b.left--;
    b.data.set(p.data, p.index * size);
    if (b.left > 0) return;
    u.parts.delete(p.hash);
    if (P.hex(await crypto.subtle.digest("SHA-256", b.data)) !== p.hash) return;
    await this.db.prepare("INSERT OR IGNORE INTO blobs (hash, data, size, used) VALUES (?, ?, ?, ?)").bind(p.hash, b.data, p.size, Date.now()).run();
    u.missing.delete(p.hash);
    if (p.hash === a.own) return await this.manifestHere(ws, a, b.data);
    if (u.missing.size === 0 && u.manifest) this.share(ws, a);
  }

  /** What's still missing from a player's upload, worked out again from D1 (after the room was unloaded). */
  async recover(a) {
    if (!a.own || a.ready) return null;
    const u = this.upload(a);
    const row = await this.db.prepare("SELECT data FROM blobs WHERE hash = ?").bind(a.own).first();
    if (!row) { u.missing = new Map([[a.own, P.MANIFEST_MAX_BYTES]]); return u; }
    const m = P.parseManifest(bytesOf(row.data));
    if (!m) return null;
    const have = await this.stored(m.files.map((f) => f.hash));
    u.manifest = m;
    u.missing = new Map(m.files.filter((f) => !have.has(f.hash)).map((f) => [f.hash, f.size]));
    return u;
  }

  share(ws, a) {
    a.ready = true;
    setAtt(ws, a);
    this.uploads.delete(a.key);
    this.broadcast(P.wearing(a.id, worn(a)));
  }

  tooBig(ws, size) {
    ws.send(P.notice(`Your cosmetics are too big to share here (${size >> 10} KB, the limit is ${MAX_OUTFIT >> 10} KB). Others won't see them.`));
  }

  /** Sends a blob (a manifest or a file) to a player who doesn't have it. Blobs are named by their hash, so knowing it is enough. */
  async fetchBlob(ws, a, hash) {
    if (!P.isHash(hash)) return;
    const k = a.key + hash, now = Date.now();
    if (now - (this.fetched.get(k) || 0) < 20_000) return;
    this.fetched.set(k, now);
    if (this.fetched.size > 2000) this.fetched.clear();
    const row = await this.db.prepare("SELECT data FROM blobs WHERE hash = ?").bind(hash).first();
    if (!row) return;
    for (const m of P.split(P.S_PART, hash, bytesOf(row.data))) safeSend(ws, m);
  }

  // ------------------------------------------------------------------ D1

  /** Which of these blobs the relay has. */
  async stored(hashes) {
    const have = new Set();
    for (let i = 0; i < hashes.length; i += 90) {
      const chunk = hashes.slice(i, i + 90);
      const { results } = await this.db.prepare(`SELECT hash FROM blobs WHERE hash IN (${chunk.map(() => "?").join(",")})`).bind(...chunk).all();
      for (const r of results) have.add(r.hash);
    }
    return have;
  }

  /** Marks blobs as used today (at most one write each per day), so worn outfits aren't cleared out. */
  async touch(hashes) {
    const now = Date.now();
    for (let i = 0; i < hashes.length; i += 90) {
      const chunk = hashes.slice(i, i + 90);
      await this.db.prepare(`UPDATE blobs SET used = ? WHERE used < ? AND hash IN (${chunk.map(() => "?").join(",")})`).bind(now, now - DAY, ...chunk).run();
    }
  }

  // ------------------------------------------------------------------ leaving

  gone(ws) {
    const a = att(ws);
    if (!a) return;
    this.uploads.delete(a.key);
    const wasIn = a.phase === "in";
    setAtt(ws, { ...a, phase: "gone" });
    if (wasIn && a.ready && a.own && !this.players().some((o) => o.ws !== ws && o.a.id === a.id)) this.broadcast(P.wearing(a.id, []));
  }

  // ------------------------------------------------------------------ helpers

  upload(a) {
    let u = this.uploads.get(a.key);
    if (!u) { u = { missing: new Map(), manifest: null, parts: new Map() }; this.uploads.set(a.key, u); }
    return u;
  }

  /** The signed-in players: [{ws, a}]. */
  players() {
    const out = [];
    for (const ws of this.ctx.getWebSockets()) { const a = att(ws); if (a && a.phase === "in") out.push({ ws, a }); }
    return out;
  }

  broadcast(msg) { for (const o of this.players()) safeSend(o.ws, msg); }
}

/** D1 gives a BLOB back as an ArrayBuffer or an array of numbers, depending on the runtime. */
function bytesOf(x) { return x instanceof Uint8Array ? x : new Uint8Array(x); }
function worn(a) { return a.ready && a.own ? [{ kind: P.KIND_OWN, hash: a.own, size: a.ownSize, name: "" }] : []; }
function att(ws) { try { return ws.deserializeAttachment(); } catch (e) { return null; } }
function setAtt(ws, a) { ws.serializeAttachment(a); }
function safeSend(ws, msg) { try { ws.send(msg); } catch (e) { /* closing */ } }
function close(ws, code, reason) { try { ws.close(code, reason); } catch (e) { /* already closed */ } }
