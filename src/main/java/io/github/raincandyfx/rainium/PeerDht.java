package io.github.raincandyfx.rainium;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Finding the other Rainium players on a server without anyone's server: a small, read-only client of
 * BitTorrent's public DHT (BEP 5, with BEP 43's read-only flag). Everyone on the same Minecraft server
 * looks up and announces the same key (a hash of the room), the way torrent clients find each other
 * without a tracker. Announcing with implied_port makes the DHT store the address our router gave this
 * very UDP socket, which is what lets peers punch through to each other (see {@link PeerNet}).
 *
 * <p>Not thread-safe: {@link PeerNet} calls it under its own lock. Sending goes through the given sender
 * (the shared socket).
 */
final class PeerDht {
    static final List<String> BOOTSTRAP = List.of(
        "router.bittorrent.com:6881", "dht.transmissionbt.com:6881", "router.utorrent.com:6881", "dht.libtorrent.org:25401");

    private static final int K = 8, ALPHA = 4, MAX_QUERIES = 60;
    private static final long QUERY_TIMEOUT = 2500, LOOKUP_TIME = 15_000;

    private final byte[] id = new byte[20];
    private final byte[] target;
    private final BiConsumer<InetSocketAddress, byte[]> sender;
    private final Consumer<InetSocketAddress> foundPeer;
    private final int port;
    private final SecureRandom random = new SecureRandom();
    private List<InetSocketAddress> bootstrap;

    /** A node of the DHT we heard of, during one lookup. */
    private static final class Node {
        final byte[] id;   // null for bootstrap nodes until they answer
        final InetSocketAddress addr;
        boolean queried, answered, failed;
        byte[] token;
        Node(byte[] id, InetSocketAddress addr) { this.id = id; this.addr = addr; }
    }

    private final Map<InetSocketAddress, Node> nodes = new LinkedHashMap<>();
    private final Map<String, InetSocketAddress> pending = new HashMap<>();   // transaction id -> where it went
    private final Map<String, Long> pendingAt = new HashMap<>();
    private final Set<InetSocketAddress> good = new HashSet<>();               // answered before: next lookup starts here
    private long lookupStarted, nextLookup;
    private int queries, lookups;
    private boolean announced;

    PeerDht(byte[] target, int port, List<InetSocketAddress> bootstrap, BiConsumer<InetSocketAddress, byte[]> sender, Consumer<InetSocketAddress> foundPeer) {
        this.target = target;
        this.port = port;
        this.bootstrap = bootstrap;
        this.sender = sender;
        this.foundPeer = foundPeer;
        random.nextBytes(id);
    }

    /** The DHT key for a room. */
    static byte[] key(String room) {
        try {
            return java.security.MessageDigest.getInstance("SHA-1").digest(("rainium-p2p-1:" + room).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Resolves the public bootstrap nodes (slow: DNS). */
    static List<InetSocketAddress> resolveBootstrap() {
        List<InetSocketAddress> out = new ArrayList<>();
        for (String hp : BOOTSTRAP) {
            int i = hp.lastIndexOf(':');
            try {
                for (InetAddress a : InetAddress.getAllByName(hp.substring(0, i)))
                    if (a.getAddress().length == 4) out.add(new InetSocketAddress(a, Integer.parseInt(hp.substring(i + 1))));
            } catch (Exception ignored) { }
        }
        return out;
    }

    /** Whether a datagram looks like a DHT message (a bencoded dictionary). */
    static boolean isDht(byte[] d, int len) { return len > 2 && d[0] == 'd' && d[len - 1] == 'e'; }

    /** Every 100 ms or so: lookups on a schedule, timeouts, the next queries. */
    void tick(long now) {
        if (lookupStarted == 0 && now >= nextLookup) startLookup(now);
        if (lookupStarted == 0) return;
        pendingAt.entrySet().removeIf(e -> {
            if (now - e.getValue() < QUERY_TIMEOUT) return false;
            Node n = nodes.get(pending.remove(e.getKey()));
            if (n != null) n.failed = true;
            return true;
        });
        boolean done = queries >= MAX_QUERIES || now - lookupStarted > LOOKUP_TIME;
        if (!done) {
            List<Node> closest = closest();
            int inFlight = pending.size();
            boolean waiting = false;
            for (Node n : closest) {
                if (n.answered) continue;
                if (!n.queried) {
                    if (inFlight >= ALPHA) { waiting = true; break; }
                    query(n, now);
                    inFlight++;
                }
                waiting = true;
            }
            if (!waiting && pending.isEmpty()) done = true;   // the K closest have all answered
        }
        if (done) finishLookup(now);
    }

    private void startLookup(long now) {
        nodes.clear();
        pending.clear();
        pendingAt.clear();
        queries = 0;
        lookupStarted = now;
        for (InetSocketAddress a : good) nodes.put(a, new Node(null, a));
        for (InetSocketAddress a : bootstrap) nodes.putIfAbsent(a, new Node(null, a));
    }

    private void finishLookup(long now) {
        // announce ourselves to the closest nodes that gave us a token
        int sent = 0;
        for (Node n : closest()) {
            if (n.token == null || sent >= K) continue;
            Map<String, Object> a = new HashMap<>();
            a.put("id", id);
            a.put("info_hash", target);
            a.put("port", port);
            a.put("implied_port", 1);
            a.put("token", n.token);
            send(n.addr, "announce_peer", a, now);
            sent++;
        }
        announced = sent > 0;
        lookups++;
        lookupStarted = 0;
        // early on, look often (others are joining too); later, now and then (an announcement lasts ~30 min)
        nextLookup = now + (lookups < 6 ? 20_000 : lookups < 15 ? 60_000 : 180_000);
        if (good.size() > 64) good.clear();
        for (Node n : nodes.values()) if (n.answered && good.size() < 64) good.add(n.addr);
    }

    /** Looks again right away (a peer just joined, say). */
    void soon(long now) { if (lookupStarted == 0) nextLookup = Math.min(nextLookup, now + 2000); }

    boolean announced() { return announced; }
    int lookups() { return lookups; }

    private List<Node> closest() {
        List<Node> l = new ArrayList<>();
        for (Node n : nodes.values()) if (!n.failed) l.add(n);
        l.sort(Comparator.comparing((Node n) -> n.id == null ? null : n.id, Comparator.nullsLast(this::compareDistance)));
        return l.subList(0, Math.min(K + ALPHA, l.size()));
    }

    private int compareDistance(byte[] a, byte[] b) {
        for (int i = 0; i < 20; i++) {
            int x = (a[i] ^ target[i]) & 0xFF, y = (b[i] ^ target[i]) & 0xFF;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private void query(Node n, long now) {
        n.queried = true;
        queries++;
        Map<String, Object> a = new HashMap<>();
        a.put("id", id);
        a.put("info_hash", target);
        send(n.addr, "get_peers", a, now);
    }

    private void send(InetSocketAddress to, String q, Map<String, Object> args, long now) {
        byte[] tid = new byte[2];
        random.nextBytes(tid);
        String t = new String(tid, StandardCharsets.ISO_8859_1);
        Map<String, Object> m = new HashMap<>();
        m.put("t", tid);
        m.put("y", "q");
        m.put("q", q);
        m.put("a", args);
        m.put("ro", 1);   // read-only: don't query us back
        if (q.equals("get_peers")) { pending.put(t, to); pendingAt.put(t, now); }
        sender.accept(to, Bencode.encode(m));
    }

    /** A DHT datagram arrived. */
    void received(InetSocketAddress from, byte[] data) {
        Map<?, ?> m;
        try {
            if (!(Bencode.decode(data) instanceof Map<?, ?> mm)) return;
            m = mm;
        } catch (IllegalArgumentException e) {
            return;
        }
        if (!"r".equals(Bencode.string(m, "y"))) return;   // we answer no queries (read-only)
        String t = Bencode.string(m, "t");
        if (t == null || !from.equals(pending.remove(t))) return;
        pendingAt.remove(t);
        if (!(m.get("r") instanceof Map<?, ?> r)) return;
        byte[] nid = Bencode.bytes(r, "id");
        if (nid == null || nid.length != 20) return;
        Node n = nodes.get(from);
        if (n == null) return;
        Node known = n.id == null ? new Node(nid, from) : n;
        if (n.id == null) { known.queried = true; nodes.put(from, known); }
        known.answered = true;
        known.token = Bencode.bytes(r, "token");
        byte[] compact = Bencode.bytes(r, "nodes");
        if (compact != null) {
            for (int i = 0; i + 26 <= compact.length; i += 26) {
                byte[] cid = Arrays.copyOfRange(compact, i, i + 20);
                InetSocketAddress a = addr(compact, i + 20);
                if (a != null && !nodes.containsKey(a) && nodes.size() < 400) nodes.put(a, new Node(cid, a));
            }
        }
        if (r.get("values") instanceof List<?> values) {
            for (Object v : values) if (v instanceof byte[] b && b.length == 6) {
                InetSocketAddress a = addr(b, 0);
                if (a != null) foundPeer.accept(a);
            }
        }
    }

    /** A compact IPv4 address and port (6 bytes). */
    static InetSocketAddress addr(byte[] b, int off) {
        int port = ((b[off + 4] & 0xFF) << 8) | (b[off + 5] & 0xFF);
        if (port == 0) return null;
        try {
            return new InetSocketAddress(InetAddress.getByAddress(Arrays.copyOfRange(b, off, off + 4)), port);
        } catch (Exception e) {
            return null;
        }
    }

    static byte[] compact(InetSocketAddress a) {
        byte[] ip = a.getAddress().getAddress();
        return new byte[] {ip[0], ip[1], ip[2], ip[3], (byte) (a.getPort() >> 8), (byte) a.getPort()};
    }
}
