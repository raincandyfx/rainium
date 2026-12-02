# Rainium relay (Cloudflare Worker)

The relay lets players with Rainium see what each other wear on themselves on servers that **don't** run Rainium, the way Online Emotes does it for Emotecraft. When a server runs Rainium (the Fabric mod or the Paper plugin), the relay isn't used and the server handles it.

It runs on Cloudflare Workers' free plan. There's no machine to look after: each Minecraft server gets a room (a Durable Object), idle rooms cost nothing, and a room's outfits are deleted an hour after everyone leaves.

## How it works

1. A few seconds after you join a server that hasn't said hello, Rainium connects to `wss://<relay>/room/<room>`. The room is a hash of the server's address, not the address itself.
2. The relay sends a challenge. Your game answers it through Mojang's session server, the same way it does when joining a server, and the relay asks Mojang whether you did. Your access token never leaves your game, and nobody can sign in as someone else. Offline accounts can't use it.
3. After that the room speaks the same protocol as a Rainium server in `own` mode. Outfits are sent once, by hash, in small parts, and only to players in the same room.

Players never connect to each other, so nobody's IP address is shown to other players.

## Limits

- Outfits up to 2 MB; at most 6 new outfits per player per 10 minutes.
- 8 connections per address and 300 players per room.
- A room keeps at most 100 outfits (the oldest unworn go first).
- Keep-alive pings are answered by Cloudflare without waking the room.

The free plan allows 100,000 Durable Object requests a day. Each sign-in is one request, and other messages from players count 20 to a request. If that runs out, the relay stops until midnight UTC, and Rainium falls back to how it works without it.

## Deploying (once)

1. Make a free Cloudflare account at <https://dash.cloudflare.com/sign-up>. Open **Workers & Pages** once so the account gets its `workers.dev` subdomain.
2. Create an API token: **My Profile > API Tokens > Create Token**, using the **Edit Cloudflare Workers** template.
3. In the GitHub repository: **Settings > Secrets and variables > Actions > New repository secret**. Add:
   - `CLOUDFLARE_API_TOKEN`: the token.
   - `CLOUDFLARE_ACCOUNT_ID`: the account ID from the right side of the Workers & Pages overview.
4. Run the **Relay (Cloudflare Worker)** workflow (Actions tab > Run workflow), or push a change to `worker/` on main. The log ends with the relay's address, like `https://rainium-relay.<you>.workers.dev`.
5. Put that address, as `wss://…`, in `RelayLink.DEFAULT_URL` in the mod.

## Testing

```
javac -d out src/main/java/io/github/raincandyfx/rainium/{NetProtocol,RelayProtocol}.java tools/workertest/Vectors.java
java -cp out io.github.raincandyfx.rainium.Vectors > out/vectors.json
node tools/workertest/worker.test.mjs out/vectors.json
```

This checks the Worker's messages byte for byte against the mod's Java protocol. It then runs a room on a fake Durable Object runtime with a fake Mojang. That covers impostors, sharing and downloading an outfit across hibernation, limits, leaving, and cleanup.
