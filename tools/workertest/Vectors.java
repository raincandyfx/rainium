package io.github.raincandyfx.rainium;

import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Prints reference messages made by the mod's own NetProtocol / RelayProtocol, as JSON, for
 * worker.test.mjs to check the relay Worker's JavaScript against, byte for byte.
 */
public final class Vectors {
    public static void main(String[] args) {
        UUID alice = UUID.fromString("f81d4fae-7dec-11d0-a765-00a0c91e6bf6");
        String h = "ab".repeat(32);
        String room = RelayProtocol.room("203.0.113.7", 25565);
        StringBuilder b = new StringBuilder("{\n");
        put(b, "room", room.getBytes());
        put(b, "welcome", NetProtocol.welcome(new NetProtocol.Welcome(NetProtocol.VERSION, NetProtocol.MODE_OWN, true, 2048 * 1024, "Rainium relay", true, false)));
        put(b, "wearing", NetProtocol.wearing(new NetProtocol.Wearing(alice, List.of(new NetProtocol.Worn(NetProtocol.KIND_OWN, h, 123456, "")))));
        put(b, "wearing_none", NetProtocol.wearing(new NetProtocol.Wearing(alice, List.of())));
        put(b, "part", NetProtocol.part(NetProtocol.S_PART, new NetProtocol.Part(h, 2, 5, 130000, new byte[] {1, 2, 3, -1})));
        put(b, "need", NetProtocol.need(h));
        put(b, "notice", NetProtocol.notice("Größe \u0000 日本 🌈 ok"));
        put(b, "challenge", RelayProtocol.challenge(new RelayProtocol.Challenge(RelayProtocol.VERSION, "00ff00ff00ff00ff00ff", "Rainium relay")));
        put(b, "ready", RelayProtocol.ready());
        put(b, "denied", RelayProtocol.denied("No."));
        put(b, "login", RelayProtocol.login(new RelayProtocol.Login(RelayProtocol.VERSION, "Alice_01", alice, room, "1.1.6")));
        put(b, "hello", NetProtocol.hello(new NetProtocol.Hello(NetProtocol.VERSION, "1.1.6")));
        put(b, "outfit", NetProtocol.outfit(new NetProtocol.Outfit(h, 70000)));
        put(b, "fetch", NetProtocol.fetch(h));
        put(b, "c_part", NetProtocol.part(NetProtocol.C_PART, new NetProtocol.Part(h, 0, 1, 3, new byte[] {9, 8, 7})));
        byte[] bigBlob = new byte[300_000];
        for (int i = 0; i < bigBlob.length; i++) bigBlob[i] = (byte) (i * 31);
        List<byte[]> rp = NetProtocol.split(NetProtocol.S_PART, NetProtocol.hash(bigBlob), bigBlob, NetProtocol.RELAY_PART);
        put(b, "relay_part_1", rp.get(1));
        put(b, "relay_parts", new byte[] {(byte) rp.size()});
        java.util.Map<String, Manifest.File> files = new java.util.LinkedHashMap<>();
        files.put("wings.json", new Manifest.File(h, 1234));
        @SuppressWarnings("unchecked") java.util.Map<String, Object> config = (java.util.Map<String, Object>) Json.parse("{\"enabled\":true,\"layers\":[{\"label\":\"wings\",\"mesh\":\"wings.json\"},{\"label\":\"sparks\",\"particles\":{}}]}");
        put(b, "manifest", new Manifest(config, files).bytes());
        b.setLength(b.length() - 2);
        System.out.println(b.append("\n}"));
    }

    static void put(StringBuilder b, String k, byte[] v) { b.append("  \"").append(k).append("\": \"").append(HexFormat.of().formatHex(v)).append("\",\n"); }
}
