// Asks Mojang's session server whether a player just "joined" with this serverId, for the Rainium relay.
// Mojang blocks requests from Cloudflare Workers, where the relay runs, so the relay asks here instead.
// GET /api/hasjoined?username=<name>&serverId=<id>  ->  {"status": <Mojang's HTTP status>, "id": "<uuid>"|null, "name": ...}
export default async function handler(req, res) {
  res.setHeader("cache-control", "no-store");
  if (req.method !== "GET") {
    res.setHeader("allow", "GET");
    res.status(405).json({ error: "method not allowed" });
    return;
  }
  const username = String(req.query.username || ""), serverId = String(req.query.serverId || "");
  if (!/^[A-Za-z0-9_]{1,16}$/.test(username) || !/^[A-Za-z0-9-]{1,64}$/.test(serverId)) {
    res.status(400).json({ error: "bad request" });
    return;
  }
  try {
    const r = await fetch(`https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${encodeURIComponent(username)}&serverId=${encodeURIComponent(serverId)}`, {
      headers: { "user-agent": "Rainium-relay" },
      signal: AbortSignal.timeout(8000),
    });
    let id = null, name = null;
    if (r.status === 200) {
      const j = await r.json();
      id = typeof j.id === "string" ? j.id : null;
      name = typeof j.name === "string" ? j.name : null;
    }
    res.status(200).json({ status: r.status, id, name });
  } catch (e) {
    res.status(502).json({ error: "could not reach Mojang" });
  }
}
