package io.github.raincandyfx.rainium;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Bencoding, the format of BitTorrent's DHT messages (see {@link PeerDht}). Strings stay as bytes,
 * dictionaries are sorted by key as the format requires. Reading is strict and bounded: anything
 * malformed throws IllegalArgumentException.
 */
final class Bencode {
    private Bencode() {}

    // ------------------------------------------------------------------ writing

    static byte[] encode(Object o) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        write(b, o);
        return b.toByteArray();
    }

    private static void write(ByteArrayOutputStream b, Object o) {
        if (o instanceof byte[] s) {
            b.writeBytes((s.length + ":").getBytes(StandardCharsets.US_ASCII));
            b.writeBytes(s);
        } else if (o instanceof String s) {
            write(b, s.getBytes(StandardCharsets.UTF_8));
        } else if (o instanceof Number n) {
            b.writeBytes(("i" + n.longValue() + "e").getBytes(StandardCharsets.US_ASCII));
        } else if (o instanceof List<?> l) {
            b.write('l');
            for (Object x : l) write(b, x);
            b.write('e');
        } else if (o instanceof Map<?, ?> m) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) sorted.put(String.valueOf(e.getKey()), e.getValue());
            b.write('d');
            for (Map.Entry<String, Object> e : sorted.entrySet()) { write(b, e.getKey()); write(b, e.getValue()); }
            b.write('e');
        } else {
            throw new IllegalArgumentException("can't bencode " + o);
        }
    }

    // ------------------------------------------------------------------ reading

    /** Decodes one value (byte[] for strings, Long, List, Map with String keys). */
    static Object decode(byte[] data) {
        int[] pos = {0};
        Object o = read(data, pos, 0);
        if (pos[0] != data.length) throw new IllegalArgumentException("trailing data");
        return o;
    }

    private static Object read(byte[] d, int[] p, int depth) {
        if (depth > 16 || p[0] >= d.length) throw new IllegalArgumentException("too deep or too short");
        byte c = d[p[0]];
        if (c == 'i') {
            int end = indexOf(d, (byte) 'e', p[0] + 1);
            String s = new String(d, p[0] + 1, end - p[0] - 1, StandardCharsets.US_ASCII);
            if (s.isEmpty() || s.length() > 20) throw new IllegalArgumentException("bad integer");
            p[0] = end + 1;
            try { return Long.parseLong(s); } catch (NumberFormatException e) { throw new IllegalArgumentException("bad integer"); }
        }
        if (c == 'l') {
            p[0]++;
            List<Object> l = new ArrayList<>();
            while (true) {
                if (p[0] >= d.length) throw new IllegalArgumentException("unterminated list");
                if (d[p[0]] == 'e') { p[0]++; return l; }
                if (l.size() > 1000) throw new IllegalArgumentException("list too long");
                l.add(read(d, p, depth + 1));
            }
        }
        if (c == 'd') {
            p[0]++;
            Map<String, Object> m = new TreeMap<>();
            while (true) {
                if (p[0] >= d.length) throw new IllegalArgumentException("unterminated dictionary");
                if (d[p[0]] == 'e') { p[0]++; return m; }
                if (m.size() > 200) throw new IllegalArgumentException("dictionary too long");
                Object k = read(d, p, depth + 1);
                if (!(k instanceof byte[] kb)) throw new IllegalArgumentException("key is not a string");
                m.put(new String(kb, StandardCharsets.ISO_8859_1), read(d, p, depth + 1));
            }
        }
        if (c >= '0' && c <= '9') {
            int colon = indexOf(d, (byte) ':', p[0]);
            String s = new String(d, p[0], colon - p[0], StandardCharsets.US_ASCII);
            if (s.length() > 7) throw new IllegalArgumentException("string too long");
            int n = Integer.parseInt(s);
            if (colon + 1 + n > d.length) throw new IllegalArgumentException("string past the end");
            byte[] out = new byte[n];
            System.arraycopy(d, colon + 1, out, 0, n);
            p[0] = colon + 1 + n;
            return out;
        }
        throw new IllegalArgumentException("bad type " + c);
    }

    private static int indexOf(byte[] d, byte b, int from) {
        for (int i = from; i < d.length && i < from + 24; i++) if (d[i] == b) return i;
        throw new IllegalArgumentException("missing " + (char) b);
    }

    /** A dictionary value as bytes, or null. */
    static byte[] bytes(Map<?, ?> m, String key) { return m.get(key) instanceof byte[] b ? b : null; }

    static String string(Map<?, ?> m, String key) {
        byte[] b = bytes(m, key);
        return b == null ? null : new String(b, StandardCharsets.ISO_8859_1);
    }
}
