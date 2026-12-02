package io.github.raincandyfx.rainium;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * The Rainium relay, for servers that don't run Rainium (the way Online Emotes does it for Emotecraft):
 * every player with Rainium on such a server connects to the relay over a WebSocket and joins a room for
 * that server, and the relay shares what each of them wears on themselves with the others in the room.
 * When the server runs Rainium itself, the relay isn't used at all.
 *
 * <p>The relay first sends a challenge; the client proves who it is the way it would to a Minecraft server
 * (Mojang's session server: joinServer on the client, hasJoined on the relay) and says which room. After
 * that, every binary message is an ordinary {@link NetProtocol} message, and the room behaves like a
 * Rainium server in "own" mode. The relay itself is a Cloudflare Worker (worker/ in the repository); the
 * relay's side of these messages is written here too, as the reference its tests check it against.
 *
 * <p>The room is a hash of the server's address, so the relay never stores which server you play on.
 */
public final class RelayProtocol {
    private RelayProtocol() {}

    public static final int VERSION = 1;
    /** Relay messages use type bytes NetProtocol never does. */
    public static final byte R_CHALLENGE = 0x60, R_LOGIN = 0x61, R_READY = 0x62, R_DENIED = 0x63;
    /** The largest message either side accepts (a relay part is 240 KB plus a header). */
    public static final int MAX_MESSAGE = 256 * 1024;

    public record Challenge(int version, String serverId, String relayName) {}
    public record Login(int version, String name, UUID id, String room, String modVersion) {}

    public static byte type(byte[] msg) { return msg.length == 0 ? -1 : msg[0]; }
    public static boolean isRelay(byte[] msg) { byte t = type(msg); return t >= R_CHALLENGE && t <= R_DENIED; }

    /** The room for a server: the same for everyone who reaches it at that address, and not the address itself. */
    public static String room(String host, int port) {
        String key = "rainium-room:" + host.strip().toLowerCase(Locale.ROOT) + ":" + port;
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 16);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ writing

    public static byte[] challenge(Challenge c) {
        return write(R_CHALLENGE, o -> { o.writeInt(c.version()); o.writeUTF(c.serverId()); o.writeUTF(c.relayName()); });
    }

    public static byte[] login(Login l) {
        return write(R_LOGIN, o -> {
            o.writeInt(l.version());
            o.writeUTF(l.name());
            o.writeLong(l.id().getMostSignificantBits());
            o.writeLong(l.id().getLeastSignificantBits());
            o.writeUTF(l.room());
            o.writeUTF(l.modVersion());
        });
    }

    public static byte[] ready() { return new byte[] {R_READY}; }

    public static byte[] denied(String why) { return write(R_DENIED, o -> o.writeUTF(why)); }

    // ------------------------------------------------------------------ reading

    public static Challenge readChallenge(byte[] msg) throws IOException {
        DataInputStream in = in(msg, R_CHALLENGE);
        return new Challenge(in.readInt(), in.readUTF(), in.readUTF());
    }

    public static String readDenied(byte[] msg) throws IOException { return in(msg, R_DENIED).readUTF(); }

    // ------------------------------------------------------------------ helpers

    private interface Body { void write(DataOutputStream o) throws IOException; }

    private static byte[] write(byte type, Body body) {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream o = new DataOutputStream(b);
            o.writeByte(type);
            body.write(o);
            return b.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static DataInputStream in(byte[] msg, byte type) throws IOException {
        if (type(msg) != type) throw new IOException("not a " + type + " message");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(msg));
        in.readByte();
        return in;
    }
}
