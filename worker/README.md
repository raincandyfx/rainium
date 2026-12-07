# Rainium relay (Cloudflare Worker)

The relay lets players with Rainium see what each other wear on themselves on servers that **don't** run Rainium, the way Online Emotes does it for Emotecraft. When a server runs Rainium (the Fabric mod or the Paper plugin), the relay isn't used and the server handles it.

It runs on Cloudflare Workers' free plan, so there's no machine to look after. Each Minecraft server gets a room (a Durable Object, which costs nothing while idle). Every file anyone shares is kept once, by its hash, in a D1 database shared by all rooms.

## How it works

1. A few seconds after you join a server that hasn't said hello, Rainium connects to `wss://<relay>/room/<room>`. The room is a hash of the server's address, not the address itself.
2. The relay sends a challenge. Your game answers it through Mojang's session server, the same way it does when joining a server, and the relay asks Mojang whether you did. Mojang blocks requests from Cloudflare Workers, so the relay asks through `rainium.vercel.app/api/hasjoined` (`api/hasjoined.js` in this repository, deployed with the site), which passes on Mojang's answer. Your access token never leaves your game, and nobody can sign in as someone else. Offline accounts can't use it.
3. After that the room speaks the same protocol as a Rainium server in `own` mode. A look is a small manifest (your settings plus the hash of each model and picture), and the relay asks only for what D1 doesn't have yet:
   - A file is uploaded once, ever, whichever servers you play on.
   - A settings change uploads only the new manifest.
   - Others download only what their own computer hasn't seen.

Players never connect to each other, so nobody's IP address is shown to other players. How cosmetics move and react is worked out on each player's computer, so nothing streams while you play.

## Staying within the free plan

| Free limit (per day) | What uses it |
|---|---|
| 100,000 Worker and 100,000 Durable Object requests | One of each per player joining a server. Messages count 20 to a request, and a player sends only a handful: the sign-in, their look, what they're missing. Keep-alive pings are WebSocket pings, which are free. |
| 5 million D1 rows read | One row per blob checked or downloaded. |
| 100,000 D1 rows written | One per new file, plus at most one "still worn" mark per file a day. |
| 500 MB in the database | Files nobody has worn for a month are deleted every day at 04:17 UTC, then the oldest go until it's under 400 MB. |

Parts are 240 KB, so a 2 MB outfit is 9 messages, not 73. Nothing is sent while a player is in the editor; their look goes out once, when they close it.

Per player: outfits up to 2 MB, files up to 1.9 MB (one D1 row each), and 8 MB of uploads per 10 minutes. There are at most 8 connections per address and 300 players per room.

If a daily limit is reached anyway, the relay stops until midnight UTC, and Rainium works as it does without the relay.

## Deploying (once)

1. Make a free Cloudflare account at <https://dash.cloudflare.com/sign-up>. Open **Workers & Pages** once so the account gets its `workers.dev` subdomain.
2. Create an API token: **My Profile > API Tokens > Create Token**, then **Use template** next to **Edit Cloudflare Workers**. Before creating it, add one more permission row: **Account / D1 / Edit**. This lets the deploy make the file store.
3. In the GitHub repository: **Settings > Secrets and variables > Actions > New repository secret**. Add:
   - `CLOUDFLARE_API_TOKEN`: the token.
   - `CLOUDFLARE_ACCOUNT_ID`: the account ID from the right side of the Workers & Pages overview.
4. Run the **Relay (Cloudflare Worker)** workflow (Actions tab > Run workflow), or push a change to `worker/` on main. The first run creates the `rainium-blobs` D1 database. The log ends with the relay's address, like `wss://rainium-relay.<you>.workers.dev`.
5. Put that address, as `wss://…`, in `RelayLink.DEFAULT_URL` in the mod.

Rainium's relay is `wss://rainium-relay.raincandyfx.workers.dev`. Every push to `worker/` on main redeploys it.

## Testing

```
javac -d out src/main/java/io/github/raincandyfx/rainium/{NetProtocol,RelayProtocol,Manifest,Json,JsonWriter}.java tools/workertest/Vectors.java
java -cp out io.github.raincandyfx.rainium.Vectors > out/vectors.json
node tools/workertest/worker.test.mjs out/vectors.json
```

This checks the Worker's messages and manifests byte for byte against the mod's Java protocol. It then runs rooms on a fake Durable Object runtime, with D1 on SQLite and a fake Mojang, and checks:

- impostors are refused, and rooms don't hear each other
- a settings change uploads only the manifest, and a look the relay has costs nothing
- a second server needs no upload at all
- an upload carries on after its room is unloaded halfway
- limits, leaving, and the daily cleanup
