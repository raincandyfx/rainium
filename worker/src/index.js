// The Rainium relay on Cloudflare Workers: lets players with Rainium see what each other wear on
// themselves on Minecraft servers that don't run Rainium. Players connect to wss://<worker>/room/<room>,
// where <room> is a hash of the server's address (RelayProtocol.room in the mod); each room is a
// Durable Object (see room.js), and every file anyone shares is kept once, by hash, in D1 (schema.sql).
// Deployed by .github/workflows/worker.yml.

import { Room } from "./room.js";

export { Room };

const MONTH = 30 * 24 * 60 * 60 * 1000;
const KEEP_BYTES = 400 << 20;   // a free D1 database holds 500 MB

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const m = url.pathname.match(/^\/room\/([0-9a-f]{32})$/);
    if (!m) {
      if (url.pathname === "/health") return Response.json({ ok: true });
      return new Response("Rainium relay. Players with the Rainium mod connect here on servers that don't run Rainium.\n", {
        headers: { "content-type": "text/plain; charset=utf-8" },
      });
    }
    if (request.headers.get("Upgrade") !== "websocket") return new Response("expected a WebSocket", { status: 426 });
    const headers = new Headers(request.headers);
    headers.set("X-Rainium-Room", m[1]);
    const stub = env.ROOMS.get(env.ROOMS.idFromName(m[1]));
    return stub.fetch(new Request(request, { headers }));
  },

  /** Once a day: files nobody has worn for a month go, then the oldest until the database fits. */
  async scheduled(event, env) {
    await tidy(env.BLOBS, Date.now());
  },
};

export async function tidy(db, now) {
  await db.prepare("DELETE FROM blobs WHERE used < ?").bind(now - MONTH).run();
  for (let i = 0; i < 50; i++) {
    const row = await db.prepare("SELECT COALESCE(SUM(size), 0) AS total FROM blobs").first();
    if (!row || row.total <= KEEP_BYTES) return;
    await db.prepare("DELETE FROM blobs WHERE hash IN (SELECT hash FROM blobs ORDER BY used ASC LIMIT 200)").run();
  }
}
