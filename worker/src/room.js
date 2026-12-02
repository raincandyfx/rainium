// One Minecraft server's room on the Rainium relay: a Durable Object holding the WebSockets of the players
// with Rainium on that server, and the outfits they wear (SQLite, deleted an hour after the room empties).
// It speaks NetProtocol like a Rainium server in "own" mode, so the mod's ServerLink needs nothing special.
//
// Hibernation: the sockets are accepted with ctx.acceptWebSocket, so an idle room costs nothing and may be
// unloaded between messages. Everything about a player lives in the socket's attachment; only an upload
// in progress lives in memory (parts arrive back to back, so the room isn't unloaded mid-upload).

import * as P from "./protocol.js";

const RELAY_NAME = "Rainium relay";
const MAX_OUTFIT = 2048 * 1024;
const MAX_PER_ADDRESS = 8;
const MAX_PLAYERS = 300;
const SIGN_IN_SECONDS = 20;
const UPLOADS_PER_10_MIN = 6;
const EMPTY_ROOM_KEEP_MS = 60 * 60 * 1000;   // an empty room's outfits are deleted after an hour
const UNWORN_KEEP_MS = 24 * 60 * 60 * 1000;
const MAX_KEPT = 100;                         // outfits a room keeps (the oldest unworn ones go first)
const SESSION = "https://sessionserver.mojang.com/session/minecraft/hasJoined";

export class Room {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.env = env;
    this.uploads = new Map();   // socket key -> {hash, data, got, left}
    this.fetched = new Map();   // socket key + hash -> when it was last sent (one per 20 seconds)
    this.sql = ctx.storage.sql;
    this.sql.exec("CREATE TABLE IF NOT EXISTS blobs (hash TEXT PRIMARY KEY, data BLOB NOT NULL, size INTEGER NOT NULL, used INTEGER NOT NULL)");
    // keep-alive pings are answered without waking the room (and cost nothing)
    if (typeof WebSocketRequestResponsePair !== "undefined") ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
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
    if (typeof message === "string") return;   // only "ping", which the auto-response answers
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
        case P.C_FETCH: return this.fetchBlob(ws, a, P.readHash(msg));
        default: return;   // hello needs no answer; a relay room has no admin panel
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
    Object.assign(a, { phase: "in", name: l.name, id: l.id, own: "", ownSize: 0, ready: false, waiting: false, uploads: [] });
    setAtt(ws, a);
    ws.send(P.ready());
    ws.send(P.welcome(RELAY_NAME, MAX_OUTFIT));
    for (const o of this.players()) if (o.ws !== ws && o.a.ready && o.a.own) ws.send(P.wearing(o.a.id, worn(o.a)));
    this.ctx.storage.deleteAlarm?.();
  }

  /** Null when the player may join, or why not. */
  async check(l, a) {
    if (l.version !== P.RELAY_VERSION) return "This relay runs a different version of Rainium's relay. Update Rainium to use it.";
    if (!P.isName(l.name) || l.room !== a.room) return "That sign-in doesn't look right.";
    if (this.env && this.env.NO_AUTH === "1") return null;   // local testing only
    const url = `${(this.env && this.env.SESSION_URL) || SESSION}?username=${encodeURIComponent(l.name)}&serverId=${encodeURIComponent(a.serverId)}`;
    let r;
    try {
      r = await fetch(url);
    } catch (e) {
      return "Couldn't reach Mojang to confirm your account. Try again in a moment.";
    }
    if (r.status !== 200) return "Couldn't confirm your Minecraft account (offline accounts can't use the relay).";
    let j;
    try { j = await r.json(); } catch (e) { return "Couldn't confirm your Minecraft account."; }
    if (P.dashed(j && j.id) !== l.id.toLowerCase()) return "That account doesn't match who you signed in as.";
    return null;
  }

  // ------------------------------------------------------------------ outfits

  async outfit(ws, a, o) {
    const hash = o.hash;
    if (hash !== "" && !P.isHash(hash)) return;
    this.uploads.delete(a.key);
    const was = a.ready && a.own;
    Object.assign(a, { own: hash, ownSize: Math.max(0, o.size), ready: false, waiting: false });
    if (hash === "") { setAtt(ws, a); if (was) this.broadcast(P.wearing(a.id, [])); return; }
    if (o.size > MAX_OUTFIT) {
      setAtt(ws, a);
      ws.send(P.notice(`Your cosmetics are too big to share here (${o.size >> 10} KB, the limit is ${MAX_OUTFIT >> 10} KB). Others won't see them.`));
      if (was) this.broadcast(P.wearing(a.id, []));
      return;
    }
    const have = this.sql.exec("SELECT size FROM blobs WHERE hash = ?", hash).toArray();
    if (have.length) {
      this.sql.exec("UPDATE blobs SET used = ? WHERE hash = ?", Date.now(), hash);
      a.ready = true;
      a.ownSize = have[0].size;
      setAtt(ws, a);
      this.broadcast(P.wearing(a.id, worn(a)));
      return;
    }
    const now = Date.now();
    a.uploads = (a.uploads || []).filter((t) => now - t < 10 * 60 * 1000);
    if (a.uploads.length >= UPLOADS_PER_10_MIN) {
      setAtt(ws, a);
      ws.send(P.notice("You changed your cosmetics a lot just now. Others will see the new look in a few minutes."));
      if (was) this.broadcast(P.wearing(a.id, []));
      return;
    }
    a.uploads.push(now);
    a.waiting = true;
    setAtt(ws, a);
    if (was) this.broadcast(P.wearing(a.id, []));
    ws.send(P.need(hash));
  }

  async uploadPart(ws, a, p) {
    if (!a.waiting || p.hash !== a.own || p.size !== a.ownSize || p.size > MAX_OUTFIT) return;
    const count = Math.max(1, Math.ceil(p.size / P.PART));
    if (p.count !== count || p.index < 0 || p.index >= count) return;
    const expect = p.index === count - 1 ? p.size - p.index * P.PART : P.PART;
    if (p.data.length !== expect) return;
    let u = this.uploads.get(a.key);
    if (!u || u.hash !== p.hash) { u = { hash: p.hash, data: new Uint8Array(p.size), got: new Uint8Array(count), left: count }; this.uploads.set(a.key, u); }
    if (u.got[p.index]) return;
    u.got[p.index] = 1;
    u.left--;
    u.data.set(p.data, p.index * P.PART);
    if (u.left > 0) return;
    this.uploads.delete(a.key);
    a.waiting = false;
    const real = P.hex(await crypto.subtle.digest("SHA-256", u.data));
    if (real !== p.hash || !P.isZip(u.data)) { setAtt(ws, a); return; }
    this.sql.exec("INSERT OR REPLACE INTO blobs (hash, data, size, used) VALUES (?, ?, ?, ?)", p.hash, u.data, p.size, Date.now());
    this.tidy();
    a.ready = true;
    setAtt(ws, a);
    this.broadcast(P.wearing(a.id, worn(a)));
  }

  fetchBlob(ws, a, hash) {
    if (!P.isHash(hash)) return;
    if (!this.players().some((o) => o.a.ready && o.a.own === hash)) return;   // only what someone wears right now
    const k = a.key + hash, now = Date.now();
    if (now - (this.fetched.get(k) || 0) < 20_000) return;
    this.fetched.set(k, now);
    if (this.fetched.size > 2000) this.fetched.clear();
    const row = this.sql.exec("SELECT data FROM blobs WHERE hash = ?", hash).toArray()[0];
    if (!row) return;
    for (const m of P.split(hash, new Uint8Array(row.data))) ws.send(m);
  }

  // ------------------------------------------------------------------ leaving and tidying

  gone(ws) {
    const a = att(ws);
    if (!a) return;
    this.uploads.delete(a.key);
    const wasIn = a.phase === "in";
    setAtt(ws, { ...a, phase: "gone" });
    if (wasIn && a.ready && a.own && !this.players().some((o) => o.ws !== ws && o.a.id === a.id)) this.broadcast(P.wearing(a.id, []));
    if (this.players().filter((o) => o.ws !== ws).length === 0) this.ctx.storage.setAlarm(Date.now() + EMPTY_ROOM_KEEP_MS);
  }

  async alarm() {
    const live = this.players();
    if (live.length === 0) { await this.ctx.storage.deleteAll(); return; }   // nobody came back: forget the room
    const worn = new Set(live.filter((o) => o.a.own).map((o) => o.a.own));
    for (const r of this.sql.exec("SELECT hash FROM blobs WHERE used < ?", Date.now() - UNWORN_KEEP_MS).toArray())
      if (!worn.has(r.hash)) this.sql.exec("DELETE FROM blobs WHERE hash = ?", r.hash);
  }

  /** Keeps at most MAX_KEPT outfits, dropping the longest-unused ones nobody wears. */
  tidy() {
    const n = this.sql.exec("SELECT COUNT(*) AS n FROM blobs").toArray()[0].n;
    if (n <= MAX_KEPT) return;
    const worn = new Set(this.players().filter((o) => o.a.own).map((o) => o.a.own));
    let extra = n - MAX_KEPT;
    for (const r of this.sql.exec("SELECT hash FROM blobs ORDER BY used ASC").toArray()) {
      if (extra <= 0) break;
      if (worn.has(r.hash)) continue;
      this.sql.exec("DELETE FROM blobs WHERE hash = ?", r.hash);
      extra--;
    }
  }

  // ------------------------------------------------------------------ helpers

  /** The signed-in players: [{ws, a}]. */
  players() {
    const out = [];
    for (const ws of this.ctx.getWebSockets()) { const a = att(ws); if (a && a.phase === "in") out.push({ ws, a }); }
    return out;
  }

  broadcast(msg) { for (const o of this.players()) safeSend(o.ws, msg); }
}

function worn(a) { return a.ready && a.own ? [{ kind: P.KIND_OWN, hash: a.own, size: a.ownSize, name: "" }] : []; }
function att(ws) { try { return ws.deserializeAttachment(); } catch (e) { return null; } }
function setAtt(ws, a) { ws.serializeAttachment(a); }
function safeSend(ws, msg) { try { ws.send(msg); } catch (e) { /* closing */ } }
function close(ws, code, reason) { try { ws.close(code, reason); } catch (e) { /* already closed */ } }
