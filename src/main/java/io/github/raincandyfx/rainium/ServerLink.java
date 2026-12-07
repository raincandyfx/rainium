package io.github.raincandyfx.rainium;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The client's side of a server that runs Rainium (Fabric mod or Paper plugin). Once the server says
 * hello, this says what you wear on yourself (the hash of its {@link Manifest}, see {@link Assets#outfit})
 * and sends whichever of its blobs the server doesn't have yet, and fetches what everyone else wears that
 * isn't on this computer already, so {@link MeshRenderLayer} can draw each player's own cosmetics on them.
 * Only files are ever sent, each once: how a cosmetic moves and reacts is worked out on every computer
 * from what the game shows of its wearer.
 *
 * <p>On a server without Rainium, the same messages go through the Rainium relay instead (see
 * {@link RelayLink}): a few seconds after joining, if the server hasn't said hello, this signs in to the
 * relay's room for that server, and everyone there with Rainium sees what the others wear on themselves.
 * If the server does turn out to run Rainium, the relay is dropped and the server handles it.
 */
final class ServerLink {
    private ServerLink() {}

    private static boolean active, told;
    private static byte mode = NetProtocol.MODE_OWN;
    private static boolean canUpload, ownAllowed = true, admin, toldLocked;
    private static java.util.Map<String, Object> adminState;   // the admin panel's contents, from the server
    private static long adminAsked;
    private static final Map<UUID, List<NetProtocol.Worn>> wearing = new HashMap<>();
    private static final ArrayDeque<byte[]> outbox = new ArrayDeque<>();
    private static final NetProtocol.Assembler downloads = new NetProtocol.Assembler(NetProtocol.HARD_MAX_BLOB, 8);
    private static final Map<String, Long> asked = new HashMap<>();
    private static String myHash = "";
    private static Assets.Shared mine;   // what I wear, to answer the server's requests for its blobs
    private static Object lastState;
    private static long dirtySince;
    private static boolean building;
    private static int ticks;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RainiumPayload.TYPE, (payload, ctx) -> received(payload.data()));
        ClientPlayConnectionEvents.JOIN.register((listener, sender, mc) -> {
            String r = roomOf(listener.getConnection());
            mc.execute(() -> { reset(); joinedAt = System.currentTimeMillis(); room = r; });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, mc) -> mc.execute(() -> { reset(); room = null; }));   // textures are freed on the render thread
    }

    // ------------------------------------------------------------------ the relay, on servers without Rainium

    private static String room;              // this server's relay room (null in singleplayer)
    private static long joinedAt, relayAt;   // when we joined; when to (re)try the relay
    private static boolean viaRelay;         // the messages come from the relay, not the server
    private static int relayTries;

    /** Whether others' cosmetics come through the relay right now (the server doesn't run Rainium). */
    static boolean viaRelay() { return active && viaRelay; }

    private static String roomOf(net.minecraft.network.Connection c) {
        try {
            if (c.isMemoryConnection()) return null;   // singleplayer (and hosting a LAN world)
            java.net.SocketAddress a = c.getRemoteAddress();
            if (a instanceof java.net.InetSocketAddress i && i.getAddress() != null) return RelayProtocol.room(i.getAddress().getHostAddress(), i.getPort());
            return a == null ? null : RelayProtocol.room(a.toString(), 0);
        } catch (Throwable t) {
            return null;
        }
    }

    /** After the relay setting changed: try at once. */
    static void relayRetryNow() {
        if (viaRelay) { viaRelay = false; dropShared(); }
        relayAt = 0;
        relayTries = 0;
    }

    /** A message from the relay (on the game thread). */
    static void fromRelay(byte[] msg) {
        if (active && !viaRelay) { RelayLink.close(); return; }   // the server runs Rainium: it's in charge
        viaRelay = true;
        received(msg, true);
    }

    /** The relay connection ended (on the game thread): try again later, unless it refused us. */
    static void relayLost(boolean retry) {
        if (viaRelay) {
            viaRelay = false;
            dropShared();
        }
        if (room == null) return;
        relayAt = retry ? System.currentTimeMillis() + Math.min(300_000L, 15_000L << Math.min(5, relayTries)) : Long.MAX_VALUE;
    }

    /** Forgets what others wear (they're drawn as before until something new arrives). */
    private static void dropShared() {
        active = false;
        told = false;
        wearing.clear();
        outbox.clear();
        downloads.clear();
        asked.clear();
        myHash = "";
        mine = null;
        lastState = null;
        RemoteOutfits.clear();
    }

    private static void relayTick(Minecraft mc) {
        if (room == null || active && !viaRelay) return;
        RelayLink.tick();
        long now = System.currentTimeMillis();
        boolean want = RainiumClient.ASSETS.editable().relay && !RelayLink.url().isEmpty();
        if (!want) {
            if (RelayLink.state() != RelayLink.State.OFF && RelayLink.state() != RelayLink.State.NO_RELAY) { RelayLink.close(); relayLost(false); }
            relayAt = 0;
            return;
        }
        if (now - joinedAt < 4000) return;   // give the server a moment to say hello first
        RelayLink.State st = RelayLink.state();
        boolean idle = st == RelayLink.State.OFF || st == RelayLink.State.FAILED || st == RelayLink.State.NO_RELAY;
        if (idle && now >= relayAt) {
            relayTries++;
            relayAt = now + 20_000;   // if this attempt hangs, try again
            RelayLink.connect(room);
        }
    }

    /** Whether this server runs Rainium (then others are drawn with what they wear, and only that). */
    static boolean active() { return active; }

    /** False when this server turned your own (client-side) cosmetics off here: they're kept, just not drawn. */
    static boolean ownAllowed() { return !active || ownAllowed; }

    /** Whether you may manage this server's Rainium (the Server tab). */
    static boolean admin() { return active && admin; }

    /** The cosmetics this server gives you, by name (shown in red in the layer list). */
    static List<NetProtocol.Worn> myServerCosmetics() {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null) return List.of();
        List<NetProtocol.Worn> out = new ArrayList<>();
        for (NetProtocol.Worn w : wornBy(mc.player.getUUID())) if (w.kind() == NetProtocol.KIND_SERVER) out.add(w);
        return out;
    }

    /** The admin panel's latest contents (null until the server answered). */
    static java.util.Map<String, Object> adminState() { return adminState; }

    /** Asks for the admin panel's contents (at most every two seconds while the panel is open). */
    static void requestAdmin(boolean now) {
        if (!admin()) return;
        long t = System.currentTimeMillis();
        if (!now && t - adminAsked < 2000) return;
        adminAsked = t;
        send(NetProtocol.adminOpen());
    }

    /** Runs an admin action: the words of a /rainiumserver command. The server answers with the panel's new contents. */
    static void runAdmin(String... args) {
        if (!admin()) return;
        adminAsked = System.currentTimeMillis();
        send(NetProtocol.adminRun(List.of(args)));
    }

    /**
     * "See myself as others see me": whether you're drawn from the copy of your outfit that came back from
     * the server or relay (uploaded, stored, downloaded and loaded exactly as another player's game does it)
     * instead of your own layers. Only once that copy is of your current look, so you never see an old one;
     * until then (and in singleplayer, or while an editor is open) your own layers are drawn as usual.
     */
    static boolean mirrored() { return mirrorState() == Mirror.ON; }

    enum Mirror { ON, OFF, NOT_HERE, EDITING, SENDING, NOT_SHARED, LOADING }

    static Mirror mirrorState() {
        Minecraft mc = Minecraft.getInstance();
        if (!RainiumClient.ASSETS.editable().mirror) return Mirror.OFF;
        if (!active || mc.player == null) return Mirror.NOT_HERE;
        if (mc.gui.screen() instanceof RainiumScreen || mc.gui.screen() instanceof ReactScreen) return Mirror.EDITING;
        if (dirtySince != 0 || building || lastState != RainiumClient.ASSETS.current()) return Mirror.SENDING;
        if (myHash.isEmpty() || !ownAllowed) return Mirror.NOT_SHARED;
        boolean back = false;
        for (NetProtocol.Worn w : wornBy(mc.player.getUUID())) if (w.kind() == NetProtocol.KIND_OWN && w.hash().equals(myHash)) back = true;
        if (!back) return Mirror.SENDING;   // uploading, or the server hasn't shared it (a notice in chat says why)
        return RemoteOutfits.state(myHash) != null ? Mirror.ON : Mirror.LOADING;
    }

    /** What a player wears according to the server (empty if nothing). */
    static List<NetProtocol.Worn> wornBy(UUID player) { return wearing.getOrDefault(player, List.of()); }

    /** Whether anyone on the server wears this outfit. */
    static boolean wanted(String hash) {
        if (!active) return false;
        for (List<NetProtocol.Worn> l : wearing.values()) for (NetProtocol.Worn w : l) if (w.hash().equals(hash)) return true;
        return false;
    }

    private static void reset() {
        RelayLink.close();
        viaRelay = false;
        relayAt = 0;
        relayTries = 0;
        active = false;
        told = false;
        toldLocked = false;
        ownAllowed = true;
        admin = false;
        adminState = null;
        wearing.clear();
        outbox.clear();
        downloads.clear();
        asked.clear();
        myHash = "";
        mine = null;
        lastState = null;
        RemoteOutfits.clear();
    }

    // ------------------------------------------------------------------ from the server

    private static void received(byte[] msg) {
        if (viaRelay && NetProtocol.type(msg) == NetProtocol.S_WELCOME) {   // the server runs Rainium after all: it takes over
            RelayLink.close();
            viaRelay = false;
            dropShared();
            relayAt = Long.MAX_VALUE;
        }
        received(msg, false);
    }

    private static void received(byte[] msg, boolean relayed) {
        if (relayed != viaRelay) return;
        try {
            switch (NetProtocol.type(msg)) {
                case NetProtocol.S_WELCOME -> {
                    NetProtocol.Welcome w = NetProtocol.readWelcome(msg);
                    if (w.version() != NetProtocol.VERSION) {
                        say(Component.translatable("rainium.server.other_version"));
                        return;
                    }
                    active = true;
                    mode = w.mode();
                    canUpload = w.canUpload();
                    admin = w.admin();
                    if (!w.ownAllowed() && !toldLocked) say(Component.translatable("rainium.server.own_off"));
                    if (w.ownAllowed() && toldLocked) say(Component.translatable("rainium.server.own_on"));
                    toldLocked = !w.ownAllowed();
                    ownAllowed = w.ownAllowed();
                    if (admin) requestAdmin(true);
                    if (!relayed) send(NetProtocol.hello(new NetProtocol.Hello(NetProtocol.VERSION, version())));   // the relay knows us already
                    lastState = null;   // build and announce my outfit (again, if the mode or my upload right changed)
                    myHash = "";
                    mine = null;
                    dirtySince = 0;
                    if (!told) {
                        told = true;
                        say(Component.translatable(relayed ? "rainium.server.relay_on" : mode == NetProtocol.MODE_OWN ? "rainium.server.shared_own" : "rainium.server.shared_server"));
                    }
                }
                case NetProtocol.S_WEARING -> {
                    NetProtocol.Wearing w = NetProtocol.readWearing(msg);
                    if (w.worn().isEmpty()) wearing.remove(w.player());
                    else wearing.put(w.player(), w.worn());
                    for (NetProtocol.Worn x : w.worn()) want(x.hash());
                }
                case NetProtocol.S_PART -> {
                    NetProtocol.Part p = NetProtocol.readPart(msg);
                    byte[] whole = downloads.add(p, System.currentTimeMillis());
                    if (whole != null) { asked.remove(p.hash()); RemoteOutfits.store(p.hash(), whole); }
                }
                case NetProtocol.S_NEED -> {   // the manifest, or one of my files the server (or relay) doesn't have yet
                    String h = NetProtocol.readHash(msg);
                    byte[] b = mine == null ? null : mine.blob(h);
                    if (b != null) outbox.addAll(NetProtocol.split(NetProtocol.C_PART, h, b, viaRelay ? NetProtocol.RELAY_PART : NetProtocol.PART));
                }
                case NetProtocol.S_NOTICE -> say(Component.literal(NetProtocol.readNotice(msg).text()));
                case NetProtocol.S_ADMIN -> {
                    Object o = Json.parse(NetProtocol.readAdmin(msg));
                    if (o instanceof java.util.Map<?, ?> m) {
                        @SuppressWarnings("unchecked") java.util.Map<String, Object> mm = (java.util.Map<String, Object>) m;
                        adminState = mm;
                    }
                }
                default -> { }
            }
        } catch (Exception e) {
            // a message we don't understand is skipped
        }
    }

    /** Asks for a blob (an outfit, or a file of one) unless it's on this computer or on its way. */
    static void want(String hash) {
        if (RemoteOutfits.have(hash) || downloads.receiving(hash)) return;
        Long t = asked.get(hash);
        if (t != null && System.currentTimeMillis() - t < 30_000) return;
        asked.put(hash, System.currentTimeMillis());
        send(NetProtocol.fetch(hash));
    }

    // ------------------------------------------------------------------ every tick

    static void tick(Minecraft mc) {
        if (mc.player != null) relayTick(mc);
        if (!active || mc.player == null) return;
        ticks++;
        // my own outfit: rebuilt two seconds after the layers change (not while an editor is open, so a
        // session of tweaking is sent once, when it's done), announced only when it differs
        Object st = RainiumClient.ASSETS.current();
        if (st != lastState) { lastState = st; dirtySince = System.currentTimeMillis(); }
        boolean editing = mc.gui.screen() instanceof RainiumScreen || mc.gui.screen() instanceof ReactScreen;
        if (editing && dirtySince != 0) dirtySince = System.currentTimeMillis();
        if (dirtySince != 0 && !building && System.currentTimeMillis() - dirtySince > 2000) {
            dirtySince = 0;
            if (mode == NetProtocol.MODE_OWN && canUpload && ownAllowed) {
                building = true;
                String name = mc.player.getName().getString();
                CompletableFuture.supplyAsync(() -> {
                    try { return RainiumClient.ASSETS.outfit(name); } catch (Exception e) { return null; }
                }).thenAccept(shared -> mc.execute(() -> {
                    building = false;
                    if (!active) return;
                    String h = shared == null ? "" : shared.hash();
                    if (h.equals(myHash)) return;
                    myHash = h;
                    mine = shared;
                    send(NetProtocol.outfit(new NetProtocol.Outfit(h, shared == null ? 0 : shared.manifest().length)));
                }));
            }
        }
        // send what's waiting, a few parts a tick
        for (int i = 0; i < 8 && !outbox.isEmpty(); i++) {
            if (!send(outbox.peek())) break;
            outbox.poll();
        }
        if (ticks % 100 == 0) {
            downloads.expire(System.currentTimeMillis(), 30_000);
            for (List<NetProtocol.Worn> l : wearing.values()) for (NetProtocol.Worn w : l) want(w.hash());
            for (String h : RemoteOutfits.missing()) want(h);   // files of outfits that are here but incomplete
            RemoteOutfits.tidy();
        }
    }

    private static boolean send(byte[] msg) {
        if (viaRelay) return RelayLink.send(msg);
        try {
            ClientPlayNetworking.send(new RainiumPayload(msg));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void say(Component text) {
        Minecraft mc = Minecraft.getInstance();
        Component c = Component.literal("[Rainium] ").append(text);
        if (mc.player != null) mc.player.sendSystemMessage(c);
    }

    static String version() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("rainium")
            .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }
}
