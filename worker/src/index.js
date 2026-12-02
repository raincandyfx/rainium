// The Rainium relay on Cloudflare Workers: lets players with Rainium see what each other wear on
// themselves on Minecraft servers that don't run Rainium. Players connect to wss://<worker>/room/<room>,
// where <room> is a hash of the server's address (RelayProtocol.room in the mod); each room is a
// Durable Object (see room.js). Deployed by .github/workflows/worker.yml.

import { Room } from "./room.js";

export { Room };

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
};
