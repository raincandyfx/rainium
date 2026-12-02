package io.github.raincandyfx.rainium;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sharing cosmetics straight between players, with no server of anyone's (opt-in, see {@link P2PLink}).
 *
 * <ul>
 *   <li><b>Finding each other:</b> {@link PeerDht} on BitTorrent's public DHT, keyed by the server's room.</li>
 *   <li><b>Connecting:</b> one UDP socket for the DHT and the peers, so the address the DHT stores is the
 *       one our router opened; both sides send hellos until they get through (hole punching).</li>
 *   <li><b>Who's who:</b> each side gives the other a challenge; the other signs in to it through Mojang
 *       (joinServer) and the first checks with Mojang (hasJoined), exactly as a server checks a player.
 *       The caller also only accepts players online on the same server.</li>
 *   <li><b>Sharing:</b> each says what it wears (a hash); outfits are pulled in 1 KB chunks with retries,
 *       and checked against their hash.</li>
 * </ul>
 *
 * Pure Java (no Minecraft): {@code tools/peertest} runs it offline with a fake DHT and lost packets.
 */
final class PeerNet {
    static final int VERSION = 1;
    static final int CHUNK = 1024, WINDOW = 48, MAX_PEERS = 48;
    private static final byte[] MAGIC = {'R', 'N', 'P', '1'};
    private static final byte HELLO = 1, PROVED = 2, OK = 3, WEAR = 4, GET = 5, DATA = 6, BYE = 7;
    private static final long HELLO_EVERY = 1000, GIVE_UP = 40_000, IDLE_DROP = 50_000, WEAR_EVERY = 10_000;

    /** Mojang, or a stand-in in tests. Both calls block. */
    interface Auth {
        void join(String serverId) throws Exception;
        /** The account that signed in with this challenge under this name, or null. */
        UUID hasJoined(String name, String serverId) throws Exception;
    }

    /** What happens, reported from the network threads. */
    interface Listener {
        /** Whether this verified player may share with us (online on our server, say). */
        boolean accept(UUID player);
        void wearing(UUID player, String hash, int size);
        void left(UUID player);
        void downloaded(String hash, byte[] data);
        /** Our own outfit's bytes, if it has this hash. */
        byte[] mine(String hash);
    }

    private final String room;
    private final String myName;
    private final UUID myId;
    private final Auth auth;
    private final Listener listener;
    private final int maxBytes;
    private final SecureRandom random = new SecureRandom();
    private final ExecutorService work = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "rainium-peers-auth"); t.setDaemon(true); return t; });
    private DatagramSocket socket;
    private PeerDht dht;
    private volatile boolean running;
    /** Test hook: drops this share of outgoing packets. */
    volatile double loss;

    private String myHash = "";
    private int mySize;

    private static final class Peer {
        final InetSocketAddress addr;
        final long myTag;                 // they put this in every packet to us
        long theirTag;
        String theirChallenge;            // what they asked us to sign in with
        final String myChallenge;         // what we asked them
        String name;
        UUID id;
        boolean signedIn;                 // we signed in to their challenge
        boolean verified;                 // Mojang confirmed who they are (and the listener accepted them)
        boolean checking, joining, okd;   // okd: they told us they verified us
        long started, lastHeard, lastHello, lastProved, lastWear;
        String hash = "";
        int size;
        // sending: a little each tick
        double tokens = 64;
        Peer(InetSocketAddress addr, long myTag, String myChallenge, long now) {
            this.addr = addr; this.myTag = myTag; this.myChallenge = myChallenge; this.started = now; this.lastHeard = now;
        }
    }

    private final Map<InetSocketAddress, Peer> peers = new HashMap<>();
    private final java.util.Set<InetSocketAddress> self = new java.util.HashSet<>();   // our own address, as the DHT gives it back

    /** A download in progress. */
    private static final class Download {
        final String hash;
        Peer from;
        int total = -1, size;
        byte[] data;
        BitSet have = new BitSet();
        final Map<Integer, Long> asked = new HashMap<>();
        long started, lastProgress;
        Download(String hash, long now) { this.hash = hash; this.started = now; this.lastProgress = now; }
    }

    private final Map<String, Download> downloads = new HashMap<>();

    PeerNet(String room, String myName, UUID myId, int maxBytes, Auth auth, Listener listener) {
        this.room = room;
        this.myName = myName;
        this.myId = myId;
        this.maxBytes = maxBytes;
        this.auth = auth;
        this.listener = listener;
    }

    // ------------------------------------------------------------------ starting and stopping

    /** Opens the socket and starts looking (bootstrap: the DHT's entry points; empty for none). */
    synchronized void start(int port, List<InetSocketAddress> bootstrap) throws SocketException {
        socket = new DatagramSocket(port);
        running = true;
        dht = new PeerDht(PeerDht.key(room), socket.getLocalPort(), bootstrap, this::sendRaw, this::found);
        Thread r = new Thread(this::readLoop, "rainium-peers-read");
        r.setDaemon(true);
        r.start();
        Thread t = new Thread(this::tickLoop, "rainium-peers-tick");
        t.setDaemon(true);
        t.start();
    }

    void stop() {
        List<Peer> all;
        synchronized (this) {
            if (!running) return;
            running = false;
            all = new ArrayList<>(peers.values());
        }
        for (Peer p : all) if (p.theirTag != 0) send(p, BYE, o -> { });
        socket.close();
        work.shutdownNow();
    }

    int localPort() { return socket == null ? 0 : socket.getLocalPort(); }
    boolean running() { return running; }

    /** How many players we share with right now. */
    synchronized int connected() { int n = 0; for (Peer p : peers.values()) if (p.verified) n++; return n; }

    /** Whether we announced ourselves on the DHT yet (others can find us). */
    synchronized boolean listed() { return dht != null && dht.announced(); }

    /** Stops sharing with a player (they left our server). */
    void drop(UUID id) {
        boolean was = false;
        synchronized (this) {
            for (Iterator<Peer> it = peers.values().iterator(); it.hasNext(); ) {
                Peer p = it.next();
                if (id.equals(p.id)) {
                    if (p.theirTag != 0) send(p, BYE, o -> { });
                    was |= p.verified;
                    it.remove();
                }
            }
        }
        if (was) listener.left(id);
    }

    /** Tries a peer's address directly (from the DHT, or a test). */
    synchronized void found(InetSocketAddress a) {
        if (!running || peers.containsKey(a) || self.contains(a) || peers.size() >= MAX_PEERS) return;
        if (a.getPort() == localPort() && (a.getAddress().isLoopbackAddress() || a.getAddress().isAnyLocalAddress())) return;   // that's us
        long now = System.currentTimeMillis();
        peers.put(a, new Peer(a, tag(), challenge(), now));
    }

    // ------------------------------------------------------------------ what we wear, what we want

    /** Our outfit changed (empty hash: nothing). */
    synchronized void setMine(String hash, int size) {
        myHash = hash == null ? "" : hash;
        mySize = size;
        for (Peer p : peers.values()) if (p.verified) { sendWear(p); p.lastWear = System.currentTimeMillis(); }
    }

    /** Downloads an outfit someone wears (once; it's reported to the listener when complete). */
    synchronized void fetch(String hash) {
        if (downloads.containsKey(hash) || !NetProtocol.isHash(hash)) return;
        Download d = new Download(hash, System.currentTimeMillis());
        d.from = wearerOf(hash, null);
        if (d.from != null) downloads.put(hash, d);
    }

    private Peer wearerOf(String hash, Peer not) {
        for (Peer p : peers.values()) if (p.verified && p != not && p.hash.equals(hash)) return p;
        return null;
    }

    // ------------------------------------------------------------------ the loops

    private void readLoop() {
        byte[] buf = new byte[2048];
        while (running) {
            DatagramPacket pk = new DatagramPacket(buf, buf.length);
            try {
                socket.receive(pk);
            } catch (IOException e) {
                if (!running) return;
                continue;
            }
            InetSocketAddress from = (InetSocketAddress) pk.getSocketAddress();
            byte[] d = java.util.Arrays.copyOf(pk.getData(), pk.getLength());
            try {
                if (PeerDht.isDht(d, d.length)) { synchronized (this) { dht.received(from, d); } }
                else if (d.length > 5 && d[0] == MAGIC[0] && d[1] == MAGIC[1] && d[2] == MAGIC[2] && d[3] == MAGIC[3]) peerPacket(from, d);
            } catch (Exception e) {
                // a bad packet is dropped
            }
        }
    }

    private void tickLoop() {
        while (running) {
            try {
                tick(System.currentTimeMillis());
                Thread.sleep(100);
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                // keep going
            }
        }
    }

    private void tick(long now) {
        List<UUID> gone = new ArrayList<>();
        synchronized (this) {
            if (!running) return;
            dht.tick(now);
            for (Iterator<Peer> it = peers.values().iterator(); it.hasNext(); ) {
                Peer p = it.next();
                p.tokens = Math.min(256, p.tokens + 25.6);   // about 256 KB a second to each peer
                boolean stale = p.verified ? now - p.lastHeard > IDLE_DROP : now - p.started > GIVE_UP;
                if (stale) {
                    it.remove();
                    if (p.verified) gone.add(p.id);
                    continue;
                }
                if (!p.okd || p.theirTag == 0) {   // still saying hello (that's the hole punching)
                    if (now - p.lastHello >= HELLO_EVERY) { p.lastHello = now; sendHello(p); }
                }
                if (p.signedIn && !p.okd && now - p.lastProved >= 1500) { p.lastProved = now; send(p, PROVED, o -> { }); }
                if (p.verified && now - p.lastWear >= WEAR_EVERY) { p.lastWear = now; sendWear(p); }
            }
            for (Iterator<Download> it = downloads.values().iterator(); it.hasNext(); ) {
                Download d = it.next();
                if (d.from == null || !peers.containsValue(d.from) || !d.from.hash.equals(d.hash)) {
                    d.from = wearerOf(d.hash, null);
                    if (d.from == null) { it.remove(); continue; }
                }
                if (now - d.lastProgress > 20_000) {   // stuck: try someone else, or give up
                    Peer other = wearerOf(d.hash, d.from);
                    if (other == null) { it.remove(); continue; }
                    d.from = other;
                    d.asked.clear();
                    d.lastProgress = now;
                }
                request(d, now);
            }
        }
        for (UUID u : gone) listener.left(u);
    }

    // ------------------------------------------------------------------ packets in

    private void peerPacket(InetSocketAddress from, byte[] d) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(d, 5, d.length - 5));
        byte type = d[4];
        long now = System.currentTimeMillis();
        Runnable after = null;
        synchronized (this) {
            if (!running) return;
            Peer p = peers.get(from);
            if (type == HELLO) {
                int version = in.readInt();
                String roomIn = in.readUTF();
                long theirTag = in.readLong(), yourTag = in.readLong();
                String challenge = in.readUTF(), name = in.readUTF();
                UUID id = new UUID(in.readLong(), in.readLong());
                if (id.equals(myId)) {   // our own hello, back through our router
                    self.add(from);
                    if (p != null && p.theirTag == 0) peers.remove(from);
                    return;
                }
                if (version != VERSION || !roomIn.equals(room) || !validName(name) || !isChallenge(challenge)) return;
                if (p == null) {   // they found us first: answer
                    if (peers.size() >= MAX_PEERS) return;
                    p = new Peer(from, tag(), challenge(), now);
                    peers.put(from, p);
                }
                if (yourTag != 0 && yourTag != p.myTag) return;
                if (p.theirTag != 0 && p.theirTag != theirTag) {   // they restarted: start over with them
                    Peer fresh = new Peer(from, tag(), challenge(), now);
                    peers.put(from, fresh);
                    if (p.verified) { UUID gone = p.id; after = () -> listener.left(gone); }
                    p = fresh;
                }
                p.lastHeard = now;
                if (p.theirTag == 0) {
                    p.theirTag = theirTag;
                    p.theirChallenge = challenge;
                    p.name = name;
                    p.id = id;
                    sendHello(p);   // so they learn our tag at once
                    Peer q = p;
                    if (!q.joining) {
                        q.joining = true;
                        work.submit(() -> signIn(q));
                    }
                }
                if (after != null) { Runnable a = after; work.submit(a); }
                return;
            }
            if (p == null || p.theirTag == 0) return;
            long tag = in.readLong();
            if (tag != p.myTag) return;   // not from them (or from before)
            p.lastHeard = now;
            switch (type) {
                case PROVED -> {   // they signed in to our challenge: ask Mojang
                    if (!p.verified && !p.checking) {
                        p.checking = true;
                        Peer q = p;
                        work.submit(() -> check(q));
                    } else if (p.verified) {
                        send(p, OK, o -> { });
                    }
                }
                case OK -> {
                    p.okd = true;
                    if (p.verified) { sendWear(p); p.lastWear = now; }
                }
                case WEAR -> {
                    if (!p.verified) return;
                    String h = in.readUTF();
                    int size = in.readInt();
                    if (!h.isEmpty() && (!NetProtocol.isHash(h) || size <= 0 || size > maxBytes)) return;
                    if (h.equals(p.hash)) return;
                    p.hash = h;
                    p.size = size;
                    UUID id = p.id;
                    after = () -> listener.wearing(id, h, size);
                }
                case GET -> {
                    if (!p.verified) return;
                    String h = in.readUTF();
                    int first = in.readInt(), count = Math.min(WINDOW, in.readInt());
                    if (!h.equals(myHash) || myHash.isEmpty()) return;
                    byte[] blob = listener.mine(h);
                    if (blob == null) return;
                    int total = (blob.length + CHUNK - 1) / CHUNK;
                    for (int i = Math.max(0, first); i < Math.min(total, first + count) && p.tokens >= 1; i++) {
                        p.tokens--;
                        int idx = i, off = i * CHUNK, len = Math.min(CHUNK, blob.length - off);
                        send(p, DATA, o -> {
                            o.writeUTF(h);
                            o.writeInt(idx);
                            o.writeInt(blob.length);
                            o.writeShort(len);
                            o.write(blob, off, len);
                        });
                    }
                }
                case DATA -> {
                    if (!p.verified) return;
                    String h = in.readUTF();
                    int idx = in.readInt(), size = in.readInt(), len = in.readUnsignedShort();
                    Download dl = downloads.get(h);
                    if (dl == null || dl.from != p || len > CHUNK || size <= 0 || size > maxBytes) return;
                    if (dl.total < 0) {
                        dl.size = size;
                        dl.total = (size + CHUNK - 1) / CHUNK;
                        dl.data = new byte[size];
                        long at = dl.asked.getOrDefault(0, now);   // the first request asked for a whole window
                        for (int i = 0; i < Math.min(WINDOW, dl.total); i++) dl.asked.put(i, at);
                    }
                    if (size != dl.size || idx < 0 || idx >= dl.total || dl.have.get(idx)) return;
                    int off = idx * CHUNK;
                    if (len != Math.min(CHUNK, size - off)) return;
                    in.readFully(dl.data, off, len);
                    dl.have.set(idx);
                    dl.asked.remove(idx);
                    dl.lastProgress = now;
                    if (dl.have.cardinality() == dl.total) {
                        downloads.remove(h);
                        byte[] whole = dl.data;
                        if (NetProtocol.hash(whole).equals(h)) after = () -> listener.downloaded(h, whole);
                    } else {
                        request(dl, now);
                    }
                }
                case BYE -> {
                    peers.remove(from);
                    if (p.verified) { UUID id = p.id; after = () -> listener.left(id); }
                }
                default -> { }
            }
        }
        if (after != null) after.run();
    }

    /** Signs in to their challenge through Mojang (off the network threads). */
    private void signIn(Peer p) {
        try {
            auth.join(p.theirChallenge);
            synchronized (this) {
                p.signedIn = true;
                p.lastProved = System.currentTimeMillis();
                send(p, PROVED, o -> { });
            }
        } catch (Exception e) {
            synchronized (this) { peers.remove(p.addr, p); }
        }
    }

    /** Asks Mojang whether they signed in to our challenge as who they say. */
    private void check(Peer p) {
        boolean ok;
        try {
            UUID real = auth.hasJoined(p.name, p.myChallenge);
            ok = p.id.equals(real) && listener.accept(p.id);
        } catch (Exception e) {
            ok = false;
        }
        boolean announce = false;
        synchronized (this) {
            p.checking = false;
            if (!ok) { peers.remove(p.addr, p); return; }
            // the same player from a new address (their network changed): keep the new one
            for (Iterator<Peer> it = peers.values().iterator(); it.hasNext(); ) {
                Peer o = it.next();
                if (o != p && o.verified && o.id.equals(p.id)) it.remove();
            }
            p.verified = true;
            send(p, OK, o -> { });
            if (p.okd) { sendWear(p); p.lastWear = System.currentTimeMillis(); }
            announce = true;
        }
        if (announce && dht != null) synchronized (this) { dht.soon(System.currentTimeMillis()); }
    }

    // ------------------------------------------------------------------ packets out

    private interface Body { void write(DataOutputStream o) throws IOException; }

    private void sendHello(Peer p) {
        sendPacket(p.addr, HELLO, o -> {
            o.writeInt(VERSION);
            o.writeUTF(room);
            o.writeLong(p.myTag);
            o.writeLong(p.theirTag);
            o.writeUTF(p.myChallenge);
            o.writeUTF(myName);
            o.writeLong(myId.getMostSignificantBits());
            o.writeLong(myId.getLeastSignificantBits());
        });
    }

    private void sendWear(Peer p) {
        String h = myHash;
        int s = mySize;
        send(p, WEAR, o -> { o.writeUTF(h); o.writeInt(s); });
    }

    private void request(Download d, long now) {
        if (d.from == null) return;
        if (d.total < 0) {   // nothing yet: ask for the first window
            Long t = d.asked.get(0);
            if (t == null || now - t > 1000) {
                d.asked.put(0, now);
                Peer p = d.from;
                send(p, GET, o -> { o.writeUTF(d.hash); o.writeInt(0); o.writeInt(WINDOW); });
            }
            return;
        }
        // re-ask what's overdue, then ask for more up to the window
        d.asked.values().removeIf(t -> now - t > 1200);
        int first = -1, count = 0;
        for (int i = d.have.nextClearBit(0); i < d.total && d.asked.size() < WINDOW; i = d.have.nextClearBit(i + 1)) {
            if (d.asked.containsKey(i)) { if (first >= 0) break; continue; }
            if (first < 0) first = i;
            else if (i != first + count) break;   // one contiguous run per request
            d.asked.put(i, now);
            count++;
        }
        if (first < 0) return;
        int f = first, c = count;
        send(d.from, GET, o -> { o.writeUTF(d.hash); o.writeInt(f); o.writeInt(c); });
    }

    private void send(Peer p, byte type, Body body) {
        if (p.theirTag == 0) return;
        long tag = p.theirTag;
        sendPacket(p.addr, type, o -> { o.writeLong(tag); body.write(o); });
    }

    private void sendPacket(InetSocketAddress to, byte type, Body body) {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(CHUNK + 128);
            DataOutputStream o = new DataOutputStream(b);
            o.write(MAGIC);
            o.writeByte(type);
            body.write(o);
            sendRaw(to, b.toByteArray());
        } catch (IOException ignored) { }
    }

    private void sendRaw(InetSocketAddress to, byte[] data) {
        if (!running || loss > 0 && random.nextDouble() < loss) return;
        try {
            socket.send(new DatagramPacket(data, data.length, to));
        } catch (IOException ignored) { }
    }

    // ------------------------------------------------------------------ helpers

    private long tag() { long t; do t = random.nextLong(); while (t == 0); return t; }

    private String challenge() {
        byte[] b = new byte[10];
        random.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    static boolean isChallenge(String s) { return s != null && s.matches("[0-9a-f]{20}"); }

    /** A name Mojang could have given. */
    static boolean validName(String s) { return s != null && s.matches("[A-Za-z0-9_]{1,16}"); }

    /** The room for a server: the same for everyone who reaches it at that address, and not the address itself. */
    static String room(String host, int port) {
        String key = "rainium-room:" + host.strip().toLowerCase(Locale.ROOT) + ":" + port;
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 16);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Mojang's UUID text without dashes. */
    static UUID parseUndashed(String s) {
        if (s == null || !s.matches("[0-9a-fA-F]{32}")) return null;
        return UUID.fromString(s.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
    }
}
