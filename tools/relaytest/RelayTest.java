package io.github.raincandyfx.rainium;

import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * The relay end to end, offline: a fake Mojang session server, the relay on a local port, and players
 * as real WebSocket clients. Run from the repository root:
 *   javac -d out src/main/java/io/github/raincandyfx/rainium/{NetProtocol,RelayProtocol,ServerCore,Json,JsonWriter}.java \
 *     relay/src/main/java/io/github/raincandyfx/rainium/RainiumRelay.java tools/relaytest/RelayTest.java
 *   java -cp out io.github.raincandyfx.rainium.RelayTest
 */
public final class RelayTest {
    static int fails;
    static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }

    static final UUID ALICE = UUID.fromString("11111111-2222-3333-4444-555555555555");
    static final UUID BOB = UUID.fromString("66666666-7777-8888-9999-000000000000");

    /** A player: a WebSocket and the messages it got. */
    static final class Player implements WebSocket.Listener {
        final LinkedBlockingQueue<byte[]> got = new LinkedBlockingQueue<>();
        final java.io.ByteArrayOutputStream partial = new java.io.ByteArrayOutputStream();
        WebSocket ws;
        volatile boolean closed;

        @Override public CompletionStage<?> onBinary(WebSocket w, ByteBuffer data, boolean last) {
            byte[] b = new byte[data.remaining()];
            data.get(b);
            partial.writeBytes(b);
            if (last) { got.add(partial.toByteArray()); partial.reset(); }
            w.request(1);
            return null;
        }
        @Override public CompletionStage<?> onClose(WebSocket w, int code, String reason) { closed = true; return null; }
        @Override public void onError(WebSocket w, Throwable t) { closed = true; }

        void send(byte[] m) { ws.sendBinary(ByteBuffer.wrap(m), true).join(); }

        /** The next message of this type (others are skipped), or null after a few seconds. */
        byte[] next(byte type) throws InterruptedException {
            long end = System.currentTimeMillis() + 5000;
            while (System.currentTimeMillis() < end) {
                byte[] m = got.poll(200, TimeUnit.MILLISECONDS);
                if (m != null && m.length > 0 && m[0] == type) return m;
            }
            return null;
        }
    }

    static Player connect(int port) throws Exception {
        Player p = new Player();
        p.ws = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI.create("ws://127.0.0.1:" + port + "/"), p).join();
        return p;
    }

    /** Signs in; returns the relay's answer (ready or denied). */
    static byte[] signIn(Player p, String name, UUID id, String room) throws Exception {
        byte[] ch = p.next(RelayProtocol.R_CHALLENGE);
        if (ch == null) return null;
        RelayProtocol.Challenge c = RelayProtocol.readChallenge(ch);
        joined.put(c.serverId(), name);   // what joinServer would tell Mojang
        p.send(RelayProtocol.login(new RelayProtocol.Login(RelayProtocol.VERSION, name, id, room, "test")));
        long end = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < end) {
            byte[] m = p.got.poll(200, TimeUnit.MILLISECONDS);
            if (m != null && (m[0] == RelayProtocol.R_READY || m[0] == RelayProtocol.R_DENIED)) return m;
        }
        return null;
    }

    static final java.util.Map<String, String> joined = new java.util.concurrent.ConcurrentHashMap<>();

    static byte[] zip(int size, long seed) throws Exception {
        var bo = new java.io.ByteArrayOutputStream();
        try (var z = new java.util.zip.ZipOutputStream(bo)) {
            z.putNextEntry(new java.util.zip.ZipEntry("outfit.json"));
            z.write("{\"format\":\"rainium-outfit-1\",\"config\":{\"layers\":[{\"label\":\"x\"}]}}".getBytes()); z.closeEntry();
            z.putNextEntry(new java.util.zip.ZipEntry("pad.bin"));
            byte[] b = new byte[size]; new Random(seed).nextBytes(b); z.write(b); z.closeEntry();
        }
        return bo.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        // pure parts first
        String room = RelayProtocol.room("Play.Example.org ", 25565);
        check(RelayProtocol.isRoom(room) && room.equals(RelayProtocol.room("play.example.org", 25565)), "room: same server, same room");
        check(!room.equals(RelayProtocol.room("play.example.org", 25566)), "room: another port, another room");
        check(RelayProtocol.parseUndashed("11111111222233334444555555555555").equals(ALICE), "undashed UUID");
        check(RelayProtocol.isName("Alice_01") && !RelayProtocol.isName("bad name") && !RelayProtocol.isName("x".repeat(17)), "names");
        RelayProtocol.Login l = RelayProtocol.readLogin(RelayProtocol.login(new RelayProtocol.Login(1, "Alice", ALICE, room, "1.2.0")));
        check(l.name().equals("Alice") && l.id().equals(ALICE) && l.room().equals(room), "login round trip");
        check(RelayProtocol.isRelay(RelayProtocol.ready()) && !RelayProtocol.isRelay(NetProtocol.fetch("x")), "relay types don't clash with NetProtocol");

        // a fake Mojang: hasJoined answers for whoever called joinServer with that serverId
        HttpServer mojang = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mojang.createContext("/hasJoined", ex -> {
            String q = ex.getRequestURI().getQuery();
            String user = q.replaceAll(".*username=([^&]*).*", "$1"), sid = q.replaceAll(".*serverId=([^&]*).*", "$1");
            UUID id = user.equals("Alice") ? ALICE : user.equals("Bob") ? BOB : null;
            if (id == null || !user.equals(joined.get(sid))) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
            byte[] body = ("{\"id\":\"" + id.toString().replace("-", "") + "\",\"name\":\"" + user + "\"}").getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        mojang.start();
        System.setProperty("rainium.sessionserver", "http://127.0.0.1:" + mojang.getAddress().getPort() + "/hasJoined");

        Path dir = Files.createTempDirectory("relaytest");
        int port = 20000 + new Random().nextInt(20000);
        Files.writeString(dir.resolve("relay.json"), "{\"port\":" + port + ",\"bind\":\"127.0.0.1\",\"data_dir\":\"" + dir.resolve("data").toString().replace("\\", "/") + "\"}");
        Thread t = new Thread(() -> { try { RainiumRelay.main(new String[] {dir.resolve("relay.json").toString()}); } catch (Exception e) { e.printStackTrace(); } });
        t.setDaemon(true);
        t.start();
        Thread.sleep(600);

        // a plain HTTP request gets a page
        var page = HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/health")).build(),
            java.net.http.HttpResponse.BodyHandlers.ofString());
        check(page.statusCode() == 200 && page.body().contains("\"ok\":true"), "health page");

        // an impostor: says it's Alice, but Mojang never heard from it
        Player liar = connect(port);
        byte[] ch = liar.next(RelayProtocol.R_CHALLENGE);
        liar.send(RelayProtocol.login(new RelayProtocol.Login(RelayProtocol.VERSION, "Alice", ALICE, room, "test")));
        byte[] no = liar.next(RelayProtocol.R_DENIED);
        check(ch != null && no != null, "impostor refused: " + (no == null ? "-" : RelayProtocol.readDenied(no)));
        // signed in as Bob's name but claims Alice's UUID
        Player swap = connect(port);
        byte[] r0 = signIn(swap, "Bob", ALICE, room);
        check(r0 != null && r0[0] == RelayProtocol.R_DENIED, "wrong UUID for the account refused");

        Player alice = connect(port), bob = connect(port), carol = connect(port);
        byte[] ra = signIn(alice, "Alice", ALICE, room);
        byte[] rb = signIn(bob, "Bob", BOB, room);
        check(ra != null && ra[0] == RelayProtocol.R_READY && rb != null && rb[0] == RelayProtocol.R_READY, "real accounts signed in");

        byte[] wa = alice.next(NetProtocol.S_WELCOME);
        check(wa != null, "welcome from the room");
        NetProtocol.Welcome w = NetProtocol.readWelcome(wa);
        check(w.mode() == NetProtocol.MODE_OWN && w.canUpload() && !w.admin() && w.ownAllowed(), "own mode, may share, not an admin");

        // Alice shares her outfit
        byte[] outfit = zip(70_000, 3);
        String h = NetProtocol.hash(outfit);
        alice.send(NetProtocol.hello(new NetProtocol.Hello(NetProtocol.VERSION, "test")));
        alice.send(NetProtocol.outfit(new NetProtocol.Outfit(h, outfit.length)));
        byte[] need = alice.next(NetProtocol.S_NEED);
        check(need != null && NetProtocol.readHash(need).equals(h), "relay asks for the outfit");
        for (byte[] part : NetProtocol.split(NetProtocol.C_PART, h, outfit)) alice.send(part);

        // Bob hears Alice wears it, fetches and gets the same bytes
        NetProtocol.Wearing seen = null;
        long end = System.currentTimeMillis() + 5000;
        while (seen == null && System.currentTimeMillis() < end) {
            byte[] m = bob.next(NetProtocol.S_WEARING);
            if (m == null) break;
            NetProtocol.Wearing x = NetProtocol.readWearing(m);
            if (x.player().equals(ALICE) && !x.worn().isEmpty()) seen = x;
        }
        check(seen != null && seen.worn().get(0).hash().equals(h) && seen.worn().get(0).kind() == NetProtocol.KIND_OWN, "Bob sees what Alice wears");
        bob.send(NetProtocol.fetch(h));
        NetProtocol.Assembler asm = new NetProtocol.Assembler(NetProtocol.HARD_MAX_BLOB, 4);
        byte[] whole = null;
        while (whole == null) {
            byte[] m = bob.next(NetProtocol.S_PART);
            if (m == null) break;
            whole = asm.add(NetProtocol.readPart(m), System.currentTimeMillis());
        }
        check(whole != null && Arrays.equals(whole, outfit), "Bob downloads Alice's outfit intact");
        check(Files.isRegularFile(dir.resolve("data/uploads/" + h + ".zip")), "kept in the shared cache");

        // another server is another room: Carol there sees nothing of Alice
        String other = RelayProtocol.room("other.example.org", 25565);
        joined.clear();
        byte[] rc = signIn(carol, "Bob", BOB, other);   // Bob's second client, on another server
        check(rc != null && rc[0] == RelayProtocol.R_READY, "same account, other room");
        boolean leaked = false;
        for (byte[] m; (m = carol.next(NetProtocol.S_WEARING)) != null; ) if (NetProtocol.readWearing(m).player().equals(ALICE)) leaked = true;
        check(!leaked, "rooms don't see each other");

        // admin messages are ignored on the relay
        alice.send(NetProtocol.adminOpen());
        check(alice.next(NetProtocol.S_ADMIN) == null, "no admin panel on the relay");

        // Alice leaves: Bob is told she wears nothing now
        alice.ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye").join();
        boolean cleared = false;
        for (byte[] m; !cleared && (m = bob.next(NetProtocol.S_WEARING)) != null; ) {
            NetProtocol.Wearing x = NetProtocol.readWearing(m);
            if (x.player().equals(ALICE) && x.worn().isEmpty()) cleared = true;
        }
        check(cleared, "leaving clears what you wore for the others");

        // an oversized message closes the connection
        Player big = connect(port);
        joined.clear();
        signIn(big, "Alice", ALICE, room);
        big.ws.sendBinary(ByteBuffer.wrap(new byte[RelayProtocol.MAX_MESSAGE + 10]), true);
        Thread.sleep(800);
        check(big.closed, "oversized message: disconnected");

        mojang.stop(0);
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
