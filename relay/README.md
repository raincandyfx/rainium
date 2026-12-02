# Rainium relay

The relay lets players with Rainium see what each other wear on themselves on servers that **don't** run Rainium. It works like Online Emotes does for Emotecraft. When a server runs Rainium (the Fabric mod or the Paper plugin), the relay isn't used and the server handles everything.

## How it works

1. A few seconds after you join a server that hasn't said hello, Rainium connects to the relay over a WebSocket.
2. The relay sends a challenge. Rainium answers it the way a Minecraft server asks: your game tells Mojang's session server "I'm joining this", and the relay asks Mojang whether you did. Your access token never leaves your game, and nobody can sign in as someone else.
3. You join a **room**, which is a hash of the server's address, so the relay doesn't store which server you're on. Everyone in the same room shares what they show on themselves, through the same code a Rainium server runs in `own` mode: outfits are sent once, by hash, in small parts, with size limits.

Offline (cracked) accounts can't sign in, because Mojang can't confirm them.

## Running it

You need Java 21 or newer. Download `rainium-relay-<version>.jar` from a release, then run:

```
java -Xmx512m -jar rainium-relay-<version>.jar
```

The first run writes `relay.json`:

| Setting | Default | |
|---|---|---|
| `bind`, `port` | `0.0.0.0`, `25599` | Where it listens (plain WebSocket). |
| `name` | `Rainium relay` | Shown to players. |
| `auth` | `true` | Sign-in through Mojang. Turn it off only for testing. |
| `trust_forwarded` | `false` | Behind a proxy, take the player's address from `X-Real-IP` / `X-Forwarded-For`. Turn it on only when the proxy sets them. |
| `max_per_address` | `8` | Connections from one address. |
| `max_connections` | `5000` | |
| `max_outfit_kb` | `2048` | The largest outfit that's shared. |
| `send_kb_per_tick` | `32` | Per player, 20 ticks a second. |
| `cache_mb` | `2048` | Uploaded outfits kept on disk (oldest first out, never one in use). |
| `data_dir` | `relay-data` | |

`GET /health` answers `{"ok":true,"players":N}`.

### TLS

Players connect with `wss://`, so put a TLS proxy in front. With [Caddy](https://caddyserver.com) the whole configuration is:

```
relay.example.com {
    reverse_proxy 127.0.0.1:25599
}
```

Then set `"trust_forwarded": true` and `"bind": "127.0.0.1"`.

### Docker

Put the jar next to the `Dockerfile` as `rainium-relay.jar`, then:

```
docker build -t rainium-relay .
docker run -d --restart unless-stopped -p 25599:25599 -v rainium-relay:/data rainium-relay
```

## Using your relay

Players enter its address (for example `wss://relay.example.com`) in **Settings > Multiplayer > Relay**. The address built into Rainium is `RelayLink.DEFAULT_URL`.
