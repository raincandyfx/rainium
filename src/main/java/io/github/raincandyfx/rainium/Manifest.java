package io.github.raincandyfx.rainium;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a player wears on themselves, as it's shared: their settings (layers, folders, physics) and the
 * files those use (meshes and pictures), each by its hash. The files are sent separately, each once:
 * a server, the relay, and every player keep them by hash, so a new look that only changes settings
 * sends only this small manifest, and a file somebody already has is never sent to them again.
 *
 * <pre>{"format":"rainium-outfit-2","config":{...},"files":{"cape.png":{"hash":"…","size":1234}}}</pre>
 */
public record Manifest(Map<String, Object> config, Map<String, File> files) {
    public static final String FORMAT = "rainium-outfit-2";
    public static final int MAX_FILES = 256, MAX_BYTES = 256 * 1024;

    public record File(String hash, int size) {}

    /** The JSON, always written the same way, so the same look always has the same hash. */
    public byte[] bytes() {
        Map<String, Object> f = new LinkedHashMap<>();
        for (Map.Entry<String, File> e : files.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("hash", e.getValue().hash());
            m.put("size", e.getValue().size());
            f.put(e.getKey(), m);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format", FORMAT);
        root.put("config", config);
        root.put("files", f);
        return JsonWriter.write(root).getBytes(StandardCharsets.UTF_8);
    }

    /** All the files' sizes together (what the outfit costs to send). */
    public long fileBytes() {
        long n = 0;
        for (File f : files.values()) n += f.size();
        return n;
    }

    /** How many layers the outfit has and whether any are particles (for a server's rules). */
    public int layers() { return config.get("layers") instanceof List<?> l ? l.size() : 0; }

    public boolean particles() {
        if (config.get("layers") instanceof List<?> l) for (Object o : l) if (o instanceof Map<?, ?> m && m.get("particles") != null) return true;
        return false;
    }

    /** Whether these bytes look like a manifest at all (cheap: before parsing). */
    public static boolean looksLike(byte[] data) {
        return data.length > 0 && data.length <= MAX_BYTES && data[0] == '{';
    }

    /** Reads a manifest; null if it isn't one or breaks the limits (it comes from another player). */
    @SuppressWarnings("unchecked")
    public static Manifest parse(byte[] data) {
        if (!looksLike(data)) return null;
        try {
            if (!(Json.parse(new String(data, StandardCharsets.UTF_8)) instanceof Map<?, ?> root)) return null;
            if (!FORMAT.equals(root.get("format")) || !(root.get("config") instanceof Map<?, ?> c)) return null;
            Map<String, File> files = new LinkedHashMap<>();
            if (root.get("files") instanceof Map<?, ?> fs) {
                if (fs.size() > MAX_FILES) return null;
                for (Map.Entry<?, ?> e : fs.entrySet()) {
                    if (!(e.getKey() instanceof String name) || !safeName(name)) return null;
                    if (!(e.getValue() instanceof Map<?, ?> fm) || !(fm.get("hash") instanceof String h) || !NetProtocol.isHash(h)) return null;
                    if (!(fm.get("size") instanceof Number n) || n.longValue() < 0 || n.longValue() > NetProtocol.HARD_MAX_BLOB) return null;
                    files.put(name, new File(h, n.intValue()));
                }
            }
            return new Manifest(Collections.unmodifiableMap((Map<String, Object>) c), Collections.unmodifiableMap(files));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A file name as layers refer to it: one plain name, no folders. */
    static boolean safeName(String n) {
        return !n.isEmpty() && n.length() <= 128 && !n.contains("/") && !n.contains("\\") && !n.equals(".") && !n.equals("..");
    }
}
