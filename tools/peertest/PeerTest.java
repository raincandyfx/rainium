package io.github.raincandyfx.rainium;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * P2P sharing end to end, offline: six fake DHT nodes on localhost, players as real PeerNets on UDP with
 * packets lost on purpose, and a stand-in for Mojang. Run from the repository root:
 *   javac -d out src/main/java/io/github/raincandyfx/rainium/{NetProtocol,Bencode,PeerDht,PeerNet}.java tools/peertest/PeerTest.java
 *   java -cp out io.github.raincandyfx.rainium.PeerTest
 */
public final class PeerTest {
    static int fails;
    static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }

    static final UUID ALICE = UUID.fromString("11111111-2222-3333-4444-555555555555");
    static final UUID BOB = UUID.fromString("66666666-7777-8888-9999-000000000000");
    static final UUID CAROL = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
    static final Map<String, UUID> ACCOUNTS = Map.of("Alice", ALICE, "Bob", BOB, "Carol", CAROL);

    /** Mojang, played locally: who signed in with which challenge. */
    static final Map<String, String> joined = new ConcurrentHashMap<>();

    static PeerNet.Auth authAs(String account) {
        return new PeerNet.Auth() {
            public void join(String serverId) { joined.put(serverId, account); }
            public UUID hasJoined(String name, String serverId) {
                String who = joined.get(serverId);
                return who != null && who.equals(name) ? ACCOUNTS.get(name) : null;
            }
        };
    }

    /** What one player saw. */
    static final class Seen implements PeerNet.Listener {
        final Set<UUID> online;
        final Map<UUID, String> wearing = new ConcurrentHashMap<>();
        final Set<UUID> left = ConcurrentHashMap.newKeySet();
        final Map<String, byte[]> got = new ConcurrentHashMap<>();
        volatile byte[] mine;
        volatile String mineHash = "";
        PeerNet net;
        Seen(Set<UUID> online) { this.online = online; }
        public boolean accept(UUID p) { return online.contains(p); }
        public void wearing(UUID p, String hash, int size) { wearing.put(p, hash); left.remove(p); if (!hash.isEmpty()) net.fetch(hash); }
        public void left(UUID p) { left.add(p); wearing.remove(p); }
        public void downloaded(String hash, byte[] data) { got.put(hash, data); }
        public byte[] mine(String hash) { return hash.equals(mineHash) ? mine : null; }
    }

    // ------------------------------------------------------------------ a tiny fake DHT

    static final class FakeNode {
        final DatagramSocket socket;
        final byte[] id = new byte[20];
        final Map<String, java.util.concurrent.CopyOnWriteArrayList<InetSocketAddress>> stored = new ConcurrentHashMap<>();
        List<FakeNode> all;
        FakeNode(Random r) throws Exception { socket = new DatagramSocket(0, InetAddress.getLoopbackAddress()); r.nextBytes(id); }
        InetSocketAddress addr() { return new InetSocketAddress(InetAddress.getLoopbackAddress(), socket.getLocalPort()); }

        void run() {
            byte[] buf = new byte[2048];
            while (!socket.isClosed()) {
                try {
                    DatagramPacket pk = new DatagramPacket(buf, buf.length);
                    socket.receive(pk);
                    Object o = Bencode.decode(Arrays.copyOf(pk.getData(), pk.getLength()));
                    if (!(o instanceof Map<?, ?> m) || !"q".equals(Bencode.string(m, "y"))) continue;
                    Map<?, ?> a = (Map<?, ?>) m.get("a");
                    String key = new String(Bencode.bytes(a, "info_hash"), java.nio.charset.StandardCharsets.ISO_8859_1);
                    InetSocketAddress from = (InetSocketAddress) pk.getSocketAddress();
                    Map<String, Object> r = new java.util.HashMap<>();
                    r.put("id", id);
                    if ("get_peers".equals(Bencode.string(m, "q"))) {
                        r.put("token", "tok");
                        java.io.ByteArrayOutputStream nodes = new java.io.ByteArrayOutputStream();
                        for (FakeNode n : all) if (n != this) { nodes.writeBytes(n.id); nodes.writeBytes(PeerDht.compact(n.addr())); }
                        r.put("nodes", nodes.toByteArray());
                        List<Object> values = new ArrayList<>();
                        for (InetSocketAddress p : stored.getOrDefault(key, new java.util.concurrent.CopyOnWriteArrayList<>())) values.add(PeerDht.compact(p));
                        if (!values.isEmpty()) r.put("values", values);
                    } else if ("announce_peer".equals(Bencode.string(m, "q"))) {
                        boolean implied = a.get("implied_port") instanceof Long l && l == 1;
                        InetSocketAddress who = implied ? from : new InetSocketAddress(from.getAddress(), ((Long) a.get("port")).intValue());
                        stored.computeIfAbsent(key, k -> new java.util.concurrent.CopyOnWriteArrayList<>()).addIfAbsent(who);
                    }
                    Map<String, Object> reply = Map.of("t", Bencode.bytes(m, "t"), "y", "r", "r", r);
                    byte[] out = Bencode.encode(reply);
                    socket.send(new DatagramPacket(out, out.length, from));
                } catch (Exception e) {
                    // ignore
                }
            }
        }
    }

    static byte[] zip(int size, long seed) throws Exception {
        var bo = new java.io.ByteArrayOutputStream();
        try (var z = new java.util.zip.ZipOutputStream(bo)) {
            z.setLevel(0);
            z.putNextEntry(new java.util.zip.ZipEntry("pad.bin"));
            byte[] b = new byte[size]; new Random(seed).nextBytes(b); z.write(b); z.closeEntry();
        }
        return bo.toByteArray();
    }

    static boolean waitFor(java.util.function.BooleanSupplier c, long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) { if (c.getAsBoolean()) return true; Thread.sleep(50); }
        return c.getAsBoolean();
    }

    public static void main(String[] args) throws Exception {
        // pure parts
        byte[] enc = Bencode.encode(Map.of("y", "q", "a", Map.of("id", new byte[] {1, 2}, "n", 5), "l", List.of("x", 7L)));
        check(new String(enc, java.nio.charset.StandardCharsets.ISO_8859_1).equals("d1:ad2:id2:\u0001\u00021:ni5ee1:ll1:xi7ee1:y1:qe"), "bencode writes sorted dictionaries");
        Map<?, ?> dec = (Map<?, ?>) Bencode.decode(enc);
        check(Bencode.string(dec, "y").equals("q") && ((Map<?, ?>) dec.get("a")).get("n").equals(5L), "bencode reads back");
        boolean threw = false;
        for (String bad : new String[] {"d1:a", "i99999999999999999999999e", "5:ab", "l".repeat(40), "x"}) {
            try { Bencode.decode(bad.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)); } catch (IllegalArgumentException e) { threw = true; continue; }
            threw = false; break;
        }
        check(threw, "bencode refuses malformed input");
        String room = PeerNet.room("Play.Example.org ", 25565);
        check(room.equals(PeerNet.room("play.example.org", 25565)) && !room.equals(PeerNet.room("play.example.org", 1)), "rooms");
        check(PeerNet.parseUndashed("11111111222233334444555555555555").equals(ALICE), "undashed UUID");
        check(Arrays.equals(PeerDht.key(room), PeerDht.key(room)) && PeerDht.key(room).length == 20, "DHT key");

        // the fake DHT
        Random r = new Random(7);
        List<FakeNode> nodes = new ArrayList<>();
        for (int i = 0; i < 6; i++) nodes.add(new FakeNode(r));
        for (FakeNode n : nodes) { n.all = nodes; Thread t = new Thread(n::run); t.setDaemon(true); t.start(); }
        List<InetSocketAddress> boot = List.of(nodes.get(0).addr());   // like the public entry points: just one to start from

        Set<UUID> online = Set.of(ALICE, BOB);   // Carol isn't on this server
        Seen sa = new Seen(online), sb = new Seen(online), sc = new Seen(Set.of(ALICE, BOB, CAROL));
        PeerNet a = new PeerNet(room, "Alice", ALICE, 4 << 20, authAs("Alice"), sa);
        PeerNet b = new PeerNet(room, "Bob", BOB, 4 << 20, authAs("Bob"), sb);
        PeerNet c = new PeerNet(room, "Carol", CAROL, 4 << 20, authAs("Carol"), sc);
        // an impostor: signs in to Mojang as Carol but says it's Bob
        Seen si = new Seen(Set.of(ALICE));
        PeerNet imp = new PeerNet(room, "Carol", BOB, 4 << 20, authAs("Carol"), si);
        sa.net = a; sb.net = b; sc.net = c; si.net = imp;
        for (PeerNet n : List.of(a, b, c, imp)) n.loss = 0.15;

        byte[] outfit = zip(300_000, 5);
        sa.mine = outfit;
        sa.mineHash = NetProtocol.hash(outfit);

        a.start(0, boot);
        a.setMine(sa.mineHash, outfit.length);
        check(waitFor(a::listed, 8000), "Alice is listed on the DHT");
        b.start(0, boot);
        c.start(0, boot);
        imp.start(0, boot);

        check(waitFor(() -> sb.wearing.containsKey(ALICE), 30_000), "Bob finds Alice through the DHT, they sign each other in, and he hears what she wears");
        check(waitFor(() -> sb.got.containsKey(sa.mineHash), 30_000), "Bob downloads Alice's 300 KB outfit (15% of packets lost)");
        check(sb.got.containsKey(sa.mineHash) && Arrays.equals(sb.got.get(sa.mineHash), outfit), "...byte for byte");

        Thread.sleep(4000);
        check(!sa.wearing.containsKey(CAROL) && !sb.wearing.containsKey(CAROL), "Carol isn't on the server: nobody accepts her");
        check(a.connected() == 1 && b.connected() == 1, "the impostor isn't accepted either (Alice: " + a.connected() + ", Bob: " + b.connected() + ")");

        // Alice changes her look: Bob hears at once
        byte[] outfit2 = zip(5_000, 9);
        sa.mine = outfit2;
        sa.mineHash = NetProtocol.hash(outfit2);
        a.setMine(sa.mineHash, outfit2.length);
        check(waitFor(() -> sb.got.containsKey(sa.mineHash), 10_000), "a new look reaches Bob");

        // Bob drops Alice (she left the server), then Alice stops
        b.drop(ALICE);
        check(sb.left.contains(ALICE), "drop: Alice gone for Bob");
        a.stop();
        check(waitFor(() -> !sb.wearing.containsKey(ALICE), 2000), "nothing of Alice is left on Bob's side");

        for (PeerNet n : List.of(b, c, imp)) n.stop();
        for (FakeNode n : nodes) n.socket.close();
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
