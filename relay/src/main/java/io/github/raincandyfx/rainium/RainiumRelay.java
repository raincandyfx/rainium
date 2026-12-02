package io.github.raincandyfx.rainium;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The Rainium relay: lets players with Rainium see what each other wear on themselves on servers that don't
 * run Rainium (see {@link RelayProtocol}). Run it with {@code java -jar rainium-relay.jar} (settings in
 * relay.json next to where it runs, made the first time) and put it behind a TLS proxy (Caddy, nginx...)
 * so clients reach it at wss://your-host/.
 *
 * <p>One thread runs every room, twenty times a second, like a server tick; each connection has a thread
 * that reads and one that writes (virtual threads).
 */
public final class RainiumRelay {
    private RainiumRelay() {}

    // ------------------------------------------------------------------ settings (relay.json)

    static final class Settings {
        String bind = "0.0.0.0";
        int port = 25599;
        String name = "Rainium relay";
        boolean auth = true;                 // players prove who they are through Mojang's session server
        boolean trustForwarded = false;      // behind a proxy: the player's address is in X-Forwarded-For / X-Real-IP
        int maxPerAddress = 8;               // connections from one address
        int maxConnections = 5000;
        int maxOutfitKb = 2048;
        int sendKbPerTick = 32;              // per player, 20 ticks a second
        int cacheMb = 2048;                  // uploaded outfits kept on disk
        String dataDir = "relay-data";

        static Settings load(Path file) throws IOException {
            Settings s = new Settings();
            if (Files.isRegularFile(file) && Json.parse(Files.readString(file, StandardCharsets.UTF_8)) instanceof Map<?, ?> m) {
                if (m.get("bind") instanceof String v) s.bind = v;
                if (m.get("port") instanceof Number v) s.port = v.intValue();
                if (m.get("name") instanceof String v) s.name = v;
                if (m.get("auth") instanceof Boolean v) s.auth = v;
                if (m.get("trust_forwarded") instanceof Boolean v) s.trustForwarded = v;
                if (m.get("max_per_address") instanceof Number v) s.maxPerAddress = v.intValue();
                if (m.get("max_connections") instanceof Number v) s.maxConnections = v.intValue();
                if (m.get("max_outfit_kb") instanceof Number v) s.maxOutfitKb = v.intValue();
                if (m.get("send_kb_per_tick") instanceof Number v) s.sendKbPerTick = v.intValue();
                if (m.get("cache_mb") instanceof Number v) s.cacheMb = v.intValue();
                if (m.get("data_dir") instanceof String v) s.dataDir = v;
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("bind", s.bind);
            out.put("port", s.port);
            out.put("name", s.name);
            out.put("auth", s.auth);
            out.put("trust_forwarded", s.trustForwarded);
            out.put("max_per_address", s.maxPerAddress);
            out.put("max_connections", s.maxConnections);
            out.put("max_outfit_kb", s.maxOutfitKb);
            out.put("send_kb_per_tick", s.sendKbPerTick);
            out.put("cache_mb", s.cacheMb);
            out.put("data_dir", s.dataDir);
            Files.writeString(file, JsonWriter.write(out), StandardCharsets.UTF_8);   // writes any setting that's missing
            return s;
        }
    }

    private static Settings settings;
    private static Path uploads;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final String SESSION = System.getProperty("rainium.sessionserver", "https://sessionserver.mojang.com/session/minecraft/hasJoined");

    private static final Set<Conn> connections = ConcurrentHashMap.newKeySet();
    private static final Map<String, AtomicInteger> perAddress = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<Runnable> events = new ConcurrentLinkedQueue<>();
    private static final Map<String, Room> rooms = new HashMap<>();   // only the tick thread touches rooms
    private static final AtomicLong logins = new AtomicLong(), denied = new AtomicLong();

    public static void main(String[] args) throws Exception {
        Path cfg = Path.of(args.length > 0 ? args[0] : "relay.json");
        settings = Settings.load(cfg);
        uploads = Path.of(settings.dataDir).resolve("uploads");
        Files.createDirectories(uploads);
        log("Rainium relay on " + settings.bind + ":" + settings.port + (settings.auth ? "" : " (WITHOUT sign-in checks: for testing only)"));
        Thread.ofPlatform().name("rainium-relay-tick").start(RainiumRelay::tickLoop);
        try (ServerSocket server = new ServerSocket()) {
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(InetAddress.getByName(settings.bind), settings.port), 256);
            while (true) {
                Socket s = server.accept();
                Thread.ofVirtual().start(() -> serve(s));
            }
        }
    }

    // ------------------------------------------------------------------ rooms (tick thread only)

    private static final class Room implements ServerCore.Platform {
        final String id;
        final ServerCore core = new ServerCore(this);
        final Map<UUID, Conn> members = new HashMap<>();
        long emptySince;

        Room(String id) {
            this.id = id;
            ServerCore.Config c = new ServerCore.Config();
            c.ownOutfits = true;
            c.uploadsByDefault = true;
            c.maxOutfitKb = settings.maxOutfitKb;
            c.sendKbPerTick = settings.sendKbPerTick;
            c.uploadCacheMb = 1 << 20;   // never tidied by the room: the relay tidies the shared folder
            core.relayRoom(c, uploads);
        }

        @Override public void send(UUID player, byte[] msg) { Conn c = members.get(player); if (c != null) c.send(msg); }
        @Override public Boolean permission(UUID player, String node) { return null; }
        @Override public boolean isOp(UUID player) { return false; }
        @Override public String name(UUID player) { Conn c = members.get(player); return c == null ? player.toString() : c.name; }
        @Override public UUID find(String nameOrUuid) {
            for (Conn c : members.values()) if (c.name.equalsIgnoreCase(nameOrUuid) || c.id.toString().equals(nameOrUuid)) return c.id;
            return null;
        }
        @Override public Collection<String> onlineNames() { List<String> l = new ArrayList<>(); for (Conn c : members.values()) l.add(c.name); return l; }
        @Override public Path dataDir() { return Path.of(settings.dataDir); }
        @Override public void info(String msg) { }
        @Override public void warn(String msg) { log(msg); }
        @Override public String serverName() { return settings.name; }
        @Override public String world(UUID player) { return ""; }
    }

    private static void join(Conn c) {
        Room r = rooms.computeIfAbsent(c.room, Room::new);
        Conn old = r.members.put(c.id, c);
        if (old != null && old != c) { r.core.playerLeft(c.id); old.close(); }   // signed in again: the newer connection wins
        r.emptySince = 0;
        r.core.playerJoined(c.id);
        r.core.rainiumJoined(c.id);
    }

    private static void received(Conn c, byte[] msg) {
        Room r = rooms.get(c.room);
        if (r == null || r.members.get(c.id) != c) return;
        byte t = NetProtocol.type(msg);
        if (t == NetProtocol.C_ADMIN_OPEN || t == NetProtocol.C_ADMIN_RUN) return;   // a relay room has no admins
        r.core.received(c.id, msg);
    }

    private static void left(Conn c) {
        Room r = rooms.get(c.room);
        if (r == null || r.members.get(c.id) != c) return;
        r.members.remove(c.id);
        r.core.playerLeft(c.id);
        if (r.members.isEmpty()) r.emptySince = System.currentTimeMillis();
    }

    private static void tickLoop() {
        long next = System.nanoTime(), ticks = 0;
        while (true) {
            try {
                for (Runnable e; (e = events.poll()) != null; ) e.run();
                long now = System.currentTimeMillis();
                rooms.values().removeIf(r -> r.emptySince != 0 && now - r.emptySince > 120_000);
                for (Room r : rooms.values()) r.core.tick();
                if (++ticks % (20 * 60) == 0) tidyUploads();
                if (ticks % (20 * 600) == 0) log(connections.size() + " connected, " + rooms.size() + " room(s), " + logins.get() + " sign-ins, " + denied.get() + " refused");
            } catch (Throwable t) {
                log("tick failed: " + t);
            }
            next += 50_000_000L;
            long wait = next - System.nanoTime();
            if (wait > 0) {
                try { TimeUnit.NANOSECONDS.sleep(wait); } catch (InterruptedException e) { return; }
            } else if (wait < -1_000_000_000L) {
                next = System.nanoTime();   // far behind: don't try to catch up
            }
        }
    }

    /** Keeps the uploaded outfits under cache_mb, oldest first, never one somebody wears right now. */
    private static void tidyUploads() {
        try {
            List<Path> files = new ArrayList<>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(uploads, "*.zip")) { for (Path f : ds) files.add(f); }
            long total = 0;
            Map<Path, Long> times = new HashMap<>();
            for (Path f : files) { total += Files.size(f); times.put(f, Files.getLastModifiedTime(f).toMillis()); }
            long limit = (long) settings.cacheMb << 20;
            if (total <= limit) return;
            Set<String> inUse = new HashSet<>();
            for (Room r : rooms.values()) inUse.addAll(r.core.inUse());
            files.sort((a, b) -> Long.compare(times.get(a), times.get(b)));
            for (Path f : files) {
                if (total <= limit) break;
                if (inUse.contains(f.getFileName().toString().replace(".zip", ""))) continue;
                total -= Files.size(f);
                Files.deleteIfExists(f);
            }
        } catch (IOException e) {
            log("could not tidy the uploads: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ one connection

    private static final class Conn {
        final Socket socket;
        final String address;
        final LinkedBlockingQueue<byte[]> out = new LinkedBlockingQueue<>();
        final AtomicLong queued = new AtomicLong();
        volatile boolean closed;
        String name = "?", room = "";
        UUID id;
        // messages per second: a burst of 400, then 200 a second
        double tokens = 400;
        long tokensAt = System.nanoTime();

        Conn(Socket socket, String address) { this.socket = socket; this.address = address; }

        void send(byte[] msg) {
            if (closed) return;
            if (queued.addAndGet(msg.length) > 16L << 20) { close(); return; }   // not reading: let it go
            out.add(msg);
        }

        boolean allow() {
            long now = System.nanoTime();
            tokens = Math.min(400, tokens + (now - tokensAt) / 1e9 * 200);
            tokensAt = now;
            if (tokens < 1) return false;
            tokens--;
            return true;
        }

        void close() {
            if (closed) return;
            closed = true;
            out.add(new byte[0]);   // wakes the writer
            try { socket.close(); } catch (IOException ignored) { }
        }
    }

    private static void serve(Socket socket) {
        Conn c = null;
        String address = socket.getInetAddress().getHostAddress();
        boolean counted = false;
        try {
            socket.setSoTimeout(20_000);
            socket.setTcpNoDelay(true);
            InputStream in = new BufferedInputStream(socket.getInputStream());
            OutputStream os = new BufferedOutputStream(socket.getOutputStream());
            Map<String, String> headers = new HashMap<>();
            String path = readRequest(in, headers);
            if (path == null) return;
            if (settings.trustForwarded) {
                String f = headers.getOrDefault("x-real-ip", headers.getOrDefault("x-forwarded-for", ""));
                if (!f.isBlank()) address = f.split(",")[0].strip();
            }
            String key = headers.get("sec-websocket-key");
            if (!"websocket".equalsIgnoreCase(headers.getOrDefault("upgrade", "")) || key == null) {
                plain(os, path.startsWith("/health")
                    ? "{\"ok\":true,\"players\":" + connections.size() + "}"
                    : "Rainium relay. Players with the Rainium mod connect here on servers that don't run Rainium.\n");
                return;
            }
            AtomicInteger n = perAddress.computeIfAbsent(address, a -> new AtomicInteger());
            counted = true;
            if (n.incrementAndGet() > settings.maxPerAddress || connections.size() >= settings.maxConnections) {
                os.write("HTTP/1.1 429 Too Many Requests\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                os.flush();
                return;
            }
            String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                .digest((key.strip() + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
            os.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "
                + accept + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            os.flush();

            Conn conn = c = new Conn(socket, address);
            connections.add(conn);
            Thread.ofVirtual().start(() -> writeLoop(conn, os));
            String serverId = HexFormat.of().formatHex(RANDOM.generateSeed(10));
            conn.send(RelayProtocol.challenge(new RelayProtocol.Challenge(RelayProtocol.VERSION, serverId, settings.name)));

            // the first message signs in
            byte[] first = readMessage(in, conn, os);
            if (first == null) return;
            RelayProtocol.Login login;
            try { login = RelayProtocol.readLogin(first); } catch (IOException e) { return; }
            String why = check(login, serverId, address);
            if (why != null) {
                denied.incrementAndGet();
                conn.send(RelayProtocol.denied(why));
                Thread.sleep(500);   // let the reason go out
                return;
            }
            logins.incrementAndGet();
            conn.name = login.name();
            conn.id = login.id();
            conn.room = login.room();
            conn.send(RelayProtocol.ready());
            events.add(() -> join(conn));
            socket.setSoTimeout(90_000);   // the client pings every 30 seconds

            while (!conn.closed) {
                byte[] msg = readMessage(in, conn, os);
                if (msg == null) break;
                if (!conn.allow()) break;
                if (msg.length == 0 || RelayProtocol.isRelay(msg)) continue;
                events.add(() -> received(conn, msg));
            }
        } catch (SocketTimeoutException | EOFException e) {
            // gone quiet or gone
        } catch (Exception e) {
            if (!(c != null && c.closed)) log("connection ended: " + e.getMessage());
        } finally {
            if (counted) {
                AtomicInteger n = perAddress.get(address);
                if (n != null && n.decrementAndGet() <= 0) perAddress.remove(address, n);
            }
            if (c != null) {
                Conn conn = c;
                connections.remove(conn);
                conn.close();
                if (conn.id != null) events.add(() -> left(conn));
            }
            try { socket.close(); } catch (IOException ignored) { }
        }
    }

    /** Null when the player may join, or why not. */
    private static String check(RelayProtocol.Login l, String serverId, String address) {
        if (l.version() != RelayProtocol.VERSION) return "This relay runs a different version of Rainium's relay. Update Rainium to use it.";
        if (!RelayProtocol.isName(l.name()) || !RelayProtocol.isRoom(l.room())) return "That sign-in doesn't look right.";
        if (!settings.auth) return null;
        try {
            String url = SESSION + "?username=" + URLEncoder.encode(l.name(), StandardCharsets.UTF_8)
                + "&serverId=" + URLEncoder.encode(serverId, StandardCharsets.UTF_8);
            HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) return "Couldn't confirm your Minecraft account (offline accounts can't use the relay).";
            if (!(Json.parse(r.body()) instanceof Map<?, ?> m) || !(m.get("id") instanceof String id)) return "Couldn't confirm your Minecraft account.";
            UUID real = RelayProtocol.parseUndashed(id);
            if (!l.id().equals(real)) return "That account doesn't match who you signed in as.";
            return null;
        } catch (Exception e) {
            return "Couldn't reach Mojang to confirm your account. Try again in a moment.";
        }
    }

    // ------------------------------------------------------------------ HTTP and WebSocket by hand

    /** Reads the request line and headers (lower-cased names); null if it isn't HTTP. */
    private static String readRequest(InputStream in, Map<String, String> headers) throws IOException {
        String first = line(in);
        if (first == null || !first.startsWith("GET ")) return null;
        String[] parts = first.split(" ");
        int count = 0;
        for (String l; (l = line(in)) != null && !l.isEmpty(); ) {
            if (++count > 64) return null;
            int i = l.indexOf(':');
            if (i > 0) headers.put(l.substring(0, i).strip().toLowerCase(Locale.ROOT), l.substring(i + 1).strip());
        }
        return parts.length > 1 ? parts[1] : "/";
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = in.read()) != -1; ) {
            if (c == '\n') return b.toString(StandardCharsets.ISO_8859_1).replace("\r", "");
            if (b.size() > 8192) return null;
            b.write(c);
        }
        return b.size() == 0 ? null : b.toString(StandardCharsets.ISO_8859_1);
    }

    private static void plain(OutputStream os, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        os.write(("HTTP/1.1 200 OK\r\nContent-Type: " + (body.startsWith("{") ? "application/json" : "text/plain; charset=utf-8")
            + "\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        os.write(b);
        os.flush();
    }

    /** The next whole binary message (pings answered, text skipped); null when the connection closes. */
    private static byte[] readMessage(InputStream in, Conn c, OutputStream os) throws IOException {
        ByteArrayOutputStream whole = null;
        while (true) {
            int b0 = in.read(), b1 = in.read();
            if (b0 < 0 || b1 < 0) return null;
            boolean fin = (b0 & 0x80) != 0;
            int op = b0 & 0x0F;
            if ((b1 & 0x80) == 0) return null;   // clients must mask
            long len = b1 & 0x7F;
            if (len == 126) len = (read(in) << 8) | read(in);
            else if (len == 127) { len = 0; for (int i = 0; i < 8; i++) len = (len << 8) | read(in); }
            if (len > RelayProtocol.MAX_MESSAGE) return null;
            byte[] mask = in.readNBytes(4);
            byte[] data = in.readNBytes((int) len);
            if (mask.length < 4 || data.length < len) return null;
            for (int i = 0; i < data.length; i++) data[i] ^= mask[i & 3];
            switch (op) {
                case 0x8 -> { c.out.add(new byte[] {(byte) 0x88, 0}); return null; }   // close
                case 0x9 -> { c.out.add(frame(0xA, data)); continue; }                // ping: pong
                case 0xA -> { continue; }
                case 0x1 -> { if (!fin) whole = null; continue; }                      // text: not used
                case 0x2, 0x0 -> {
                    if (op == 0x2) whole = new ByteArrayOutputStream();
                    if (whole == null) return null;
                    whole.write(data);
                    if (whole.size() > RelayProtocol.MAX_MESSAGE) return null;
                    if (fin) return whole.toByteArray();
                }
                default -> { return null; }
            }
        }
    }

    private static int read(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new EOFException();
        return b;
    }

    /** A server-to-client frame (never masked). */
    private static byte[] frame(int op, byte[] data) {
        int n = data.length, head = n < 126 ? 2 : n < 65536 ? 4 : 10;
        byte[] f = new byte[head + n];
        f[0] = (byte) (0x80 | op);
        if (n < 126) f[1] = (byte) n;
        else if (n < 65536) { f[1] = 126; f[2] = (byte) (n >> 8); f[3] = (byte) n; }
        else { f[1] = 127; for (int i = 0; i < 8; i++) f[2 + i] = (byte) ((long) n >> (56 - 8 * i)); }
        System.arraycopy(data, 0, f, head, n);
        return f;
    }

    private static void writeLoop(Conn c, OutputStream os) {
        try {
            while (!c.closed) {
                byte[] m = c.out.poll(30, TimeUnit.SECONDS);
                if (m == null) { os.write(frame(0x9, new byte[0])); os.flush(); continue; }   // keep the line alive
                if (m.length == 0) break;
                boolean raw = m.length == 2 && (m[0] & 0xFF) == 0x88 || (m.length > 0 && (m[0] & 0xFF) == 0x8A);   // close / pong already framed
                if (raw) os.write(m);
                else { c.queued.addAndGet(-m.length); os.write(frame(0x2, m)); }
                if (c.out.isEmpty()) os.flush();
            }
            os.flush();
        } catch (Exception e) {
            // the reader notices
        } finally {
            c.close();
        }
    }

    static void log(String msg) {
        System.out.println("[" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) + "] " + msg);
    }
}
