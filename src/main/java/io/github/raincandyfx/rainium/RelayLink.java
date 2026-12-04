package io.github.raincandyfx.rainium;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The client's connection to the Rainium relay (see {@link RelayProtocol}), used by {@link ServerLink} on
 * servers that don't run Rainium. Everything arrives on the game thread through {@link ServerLink}.
 */
final class RelayLink {
    private RelayLink() {}

    /** Rainium's own relay. Settings > Multiplayer can point at another one. */
    static final String DEFAULT_URL = "wss://rainium-relay.raincandyfx.workers.dev";

    enum State { OFF, CONNECTING, SIGNING_IN, CONNECTED, REFUSED, FAILED, NO_RELAY }

    private static volatile State state = State.OFF;
    private static volatile String detail = "";
    private static volatile WebSocket ws;
    private static volatile int generation;   // a closed connection's late messages are ignored
    private static CompletableFuture<?> sending = CompletableFuture.completedFuture(null);
    private static final AtomicInteger inFlight = new AtomicInteger();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    static State state() { return state; }
    static String detail() { return detail; }
    static boolean connected() { return state == State.CONNECTED; }

    /** The relay this player uses: their own setting, else Rainium's. Empty when there's none. */
    static String url() {
        String u = RainiumClient.ASSETS.editable().relayUrl;
        u = u == null || u.isBlank() ? DEFAULT_URL : u.strip();
        if (!u.isEmpty() && !u.contains("://")) u = "wss://" + u;
        return u;
    }

    /** Connects and signs in to this room; messages then go to ServerLink.fromRelay. */
    static void connect(String room) {
        close();
        String url = url();
        if (url.isEmpty()) { state = State.NO_RELAY; detail = ""; return; }
        int gen = ++generation;
        state = State.CONNECTING;
        detail = "";
        URI uri;
        try {
            uri = URI.create(url.replaceAll("/+$", "") + "/room/" + room);
        } catch (IllegalArgumentException e) {
            fail(gen, State.FAILED, "bad address");
            return;
        }
        HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10)).buildAsync(uri, new Listener(gen, room))
            .whenComplete((w, err) -> {
                if (err != null) { fail(gen, State.FAILED, reason(err)); return; }
                if (gen != generation) { w.abort(); return; }
                ws = w;
                sending = CompletableFuture.completedFuture(null);
                inFlight.set(0);
                state = State.SIGNING_IN;
            });
    }

    static void close() {
        generation++;
        WebSocket w = ws;
        ws = null;
        if (w != null) {
            try { w.sendClose(WebSocket.NORMAL_CLOSURE, "bye").orTimeout(2, java.util.concurrent.TimeUnit.SECONDS).whenComplete((a, b) -> w.abort()); }
            catch (Exception e) { w.abort(); }
        }
        state = State.OFF;
        detail = "";
    }

    private static long pingedAt;

    /** Every tick: a keep-alive now and then (a WebSocket ping: Cloudflare answers it, free, without waking the room). */
    static synchronized void tick() {
        WebSocket w = ws;
        if (w == null || state != State.CONNECTED) return;
        long now = System.currentTimeMillis();
        if (now - pingedAt < 30_000 || inFlight.get() > 0) return;
        pingedAt = now;
        inFlight.incrementAndGet();
        sending = sending.handle((a, b) -> null).thenCompose(x -> w.sendPing(ByteBuffer.allocate(0)))
            .whenComplete((a, b) -> inFlight.decrementAndGet());
    }

    /** Sends a message; false when too much is still on its way (try again next tick). */
    static synchronized boolean send(byte[] msg) {
        WebSocket w = ws;
        if (w == null || state != State.CONNECTED && !RelayProtocol.isRelay(msg)) return false;
        if (inFlight.get() > 64) return false;
        inFlight.incrementAndGet();
        sending = sending.handle((a, b) -> null).thenCompose(x -> w.sendBinary(ByteBuffer.wrap(msg), true))
            .whenComplete((a, b) -> inFlight.decrementAndGet());
        return true;
    }

    private static void fail(int gen, State s, String why) {
        if (gen != generation) return;
        if (state == State.REFUSED || state == State.FAILED && s == State.FAILED) return;   // already told ServerLink
        state = s;
        detail = why;
        ws = null;
        Minecraft.getInstance().execute(() -> ServerLink.relayLost(s != State.REFUSED));
    }

    private static String reason(Throwable t) {
        while (t.getCause() != null && t != t.getCause()) t = t.getCause();
        String m = t.getMessage();
        return m == null || m.isBlank() ? t.getClass().getSimpleName() : m;
    }

    /**
     * Proves who you are to the relay the way a server would ask (Mojang's joinServer with the relay's
     * challenge). The session service is found by its joinServer(UUID, String, String) method, because its
     * class and where Minecraft keeps it differ between game versions.
     */
    private static void joinServer(String serverId) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        User user = mc.getUser();
        Object[] svc = sessionService(mc);
        if (svc == null) throw new IllegalStateException("no session service");
        try {
            ((Method) svc[1]).invoke(svc[0], user.getProfileId(), user.getAccessToken(), serverId);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof Exception x ? x : e;
        }
    }

    /** The session service and its joinServer method, or null. */
    private static Object[] sessionService(Minecraft mc) throws Exception {
        for (Method m : mc.getClass().getMethods()) {
            if (m.getParameterCount() != 0 || m.getReturnType().isPrimitive() || m.getDeclaringClass() == Object.class) continue;
            Method join = joinMethod(m.getReturnType());
            if (join != null) { Object o = m.invoke(mc); if (o != null) return new Object[] {o, join}; }
        }
        for (Method m : mc.getClass().getMethods()) {   // newer versions: Minecraft.services().sessionService()
            if (m.getParameterCount() != 0 || m.getReturnType().isPrimitive() || m.getDeclaringClass() == Object.class) continue;
            for (Method n : m.getReturnType().getMethods()) {
                if (n.getParameterCount() != 0 || n.getReturnType().isPrimitive() || n.getDeclaringClass() == Object.class) continue;
                Method join = joinMethod(n.getReturnType());
                if (join == null) continue;
                Object holder = m.invoke(mc);
                Object o = holder == null ? null : n.invoke(holder);
                if (o != null) return new Object[] {o, join};
            }
        }
        return null;
    }

    private static Method joinMethod(Class<?> c) {
        try {
            return c.getMethod("joinServer", java.util.UUID.class, String.class, String.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static final class Listener implements WebSocket.Listener {
        final int gen;
        final String room;
        final ByteArrayOutputStream partial = new ByteArrayOutputStream();

        Listener(int gen, String room) { this.gen = gen; this.room = room; }

        @Override public void onOpen(WebSocket w) { w.request(1); }

        @Override
        public CompletionStage<?> onBinary(WebSocket w, ByteBuffer data, boolean last) {
            byte[] b = new byte[data.remaining()];
            data.get(b);
            partial.writeBytes(b);
            if (partial.size() > RelayProtocol.MAX_MESSAGE) { w.abort(); fail(gen, State.FAILED, "message too big"); return null; }
            if (last) {
                byte[] msg = partial.toByteArray();
                partial.reset();
                handle(w, msg);
            }
            w.request(1);
            return null;
        }

        private void handle(WebSocket w, byte[] msg) {
            if (gen != generation) return;
            try {
                switch (RelayProtocol.type(msg)) {
                    case RelayProtocol.R_CHALLENGE -> {
                        RelayProtocol.Challenge c = RelayProtocol.readChallenge(msg);
                        if (c.version() != RelayProtocol.VERSION) { fail(gen, State.REFUSED, "relay version " + c.version()); w.abort(); return; }
                        CompletableFuture.runAsync(() -> {   // joinServer talks to Mojang: not on the socket's thread
                            try {
                                joinServer(c.serverId());
                                User u = Minecraft.getInstance().getUser();
                                ws = w;
                                send(RelayProtocol.login(new RelayProtocol.Login(RelayProtocol.VERSION, u.getName(), u.getProfileId(), room, ServerLink.version())));
                            } catch (Throwable e) {
                                fail(gen, State.REFUSED, "sign-in failed (" + reason(e) + ")");
                                w.abort();
                            }
                        });
                    }
                    case RelayProtocol.R_READY -> {
                        state = State.CONNECTED;
                        detail = "";
                    }
                    case RelayProtocol.R_DENIED -> {
                        String why = RelayProtocol.readDenied(msg);
                        fail(gen, State.REFUSED, why);
                        w.abort();
                    }
                    default -> {
                        if (state != State.CONNECTED) return;
                        Minecraft.getInstance().execute(() -> { if (gen == generation) ServerLink.fromRelay(msg); });
                    }
                }
            } catch (Exception e) {
                // a message we don't understand is skipped
            }
        }

        @Override
        public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) { w.request(1); return null; }

        @Override
        public CompletionStage<?> onClose(WebSocket w, int code, String reason) {
            if (state != State.REFUSED) fail(gen, State.FAILED, reason == null || reason.isBlank() ? "closed" : reason);
            return null;
        }

        @Override
        public void onError(WebSocket w, Throwable error) { fail(gen, State.FAILED, reason(error)); }
    }
}
