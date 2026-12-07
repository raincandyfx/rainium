package io.github.raincandyfx.rainium;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Parsed contents of config/rainium/layers.json. Pure data; no Minecraft classes. */
final class LayerConfig {
    enum ShowOn { SELF, ALL, OTHERS, LISTED, NOBODY }
    enum Anchor {
        BODY, ROOT, HEAD, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG;   // left/right are the player's own
        boolean limb() { return ordinal() >= LEFT_ARM.ordinal(); }
        Anchor opposite() {
            return switch (this) {
                case LEFT_ARM -> RIGHT_ARM; case RIGHT_ARM -> LEFT_ARM;
                case LEFT_LEG -> RIGHT_LEG; case RIGHT_LEG -> LEFT_LEG;
                default -> this;
            };
        }
    }
    enum Render { CUTOUT, CUTOUT_NO_CULL, TRANSLUCENT, TRANSLUCENT_CULL, EMISSIVE, TRANSLUCENT_EMISSIVE }

    static final class Layer {
        boolean enabled = true;
        String mesh;
        List<String> groups;          // null = all groups
        String texture;               // file in the config folder, or "namespace:path" resource id; null = white
        Render render = Render.CUTOUT_NO_CULL;
        int color = 0xFFFFFFFF;       // ARGB; alpha is the editor's Opacity
        float hue = 0;                // degrees, -180..180; shifts the texture's (and colour's) hue
        boolean fullbright = false;
        Anchor anchor = Anchor.BODY;
        float[] offset = {0, 0, 0};   // blocks (1 = 16 model pixels), model space
        float[] rotation = {0, 0, 0}; // degrees, applied X then Y then Z
        float[] scale = {1, 1, 1};
        boolean yUp = false;          // mesh authored Y-up/front=+Z (Blender/glTF); converted to model space
        float spin = 0;               // degrees per second around an upright axis through the spin centre; 0 = still
        String spinCenter;            // null = the layer itself; "anchor:head" etc. = that anchor; "layer:<name>" = another layer's origin
        boolean physics = true;
        boolean mirror = false;       // also draw a copy mirrored across X
        int order = -1;               // submit order; -1 = automatic (0 opaque, 1 translucent, 2 emissive)
        boolean hideWhenFlying = false;
        Audience show = new Audience();   // who this layer shows on; unset parts come from its folder, then Settings
        String label;
        String folder;                // null = not in a folder
        String preset;                // "presetId:part" when created from a preset (for Reset to preset)
        Particles particles;          // non-null for a particle emitter (then there is no mesh)
        React.Graph reactions;        // what it does when things happen to the wearer (null = nothing)

        boolean isParticles() { return particles != null; }

        Map<String, Object> toJson() {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("name", label);
            if (folder != null) m.put("folder", folder);
            if (preset != null) m.put("preset", preset);
            if (!enabled) m.put("enabled", false);
            if (particles != null) m.put("particles", particles.toJson());
            else {
                m.put("mesh", mesh);
                m.put("groups", groups == null ? "*" : new ArrayList<Object>(groups));
            }
            if (texture != null) m.put("texture", texture);
            m.put("render", render.name().toLowerCase(Locale.ROOT));
            if (color != 0xFFFFFFFF) m.put("color", String.format("#%08X", color));
            if (hue != 0) m.put("hue", (double) hue);
            if (fullbright) m.put("fullbright", true);
            m.put("anchor", anchor.name().toLowerCase(Locale.ROOT));
            m.put("offset", vec(offset));
            m.put("rotation", vec(rotation));
            m.put("scale", scale[0] == scale[1] && scale[1] == scale[2] ? (Object) (double) scale[0] : vec(scale));
            if (yUp) m.put("coords", "y_up");
            if (spin != 0) m.put("spin", (double) spin);
            if (spinCenter != null) m.put("spin_center", spinCenter);
            if (mirror) m.put("mirror", true);
            m.put("physics", physics);
            if (hideWhenFlying) m.put("hide_when_flying", true);
            if (!show.isDefault()) m.put("show", show.toJson());
            if (order >= 0) m.put("order", order);
            if (reactions != null && !reactions.isEmpty()) m.put("reactions", reactions.toJson());
            return m;
        }

        private static List<Object> vec(float[] v) { return List.of((double) v[0], (double) v[1], (double) v[2]); }
    }

    static final class Physics {
        float stiffness = 9f;      // spring angular frequency (rad/s)
        float damping = 0.75f;     // damping ratio (1 = critically damped)
        float lag = 0.035f;        // offset per (block/second) of movement
        float maxLag = 0.18f;      // blocks
        float yawLag = 0.06f;      // degrees of sway per (degree/second) of body turn
        float maxYaw = 14f;        // degrees
        float swayDeg = 1.5f;      // idle sway amplitude
        float swayHz = 0.25f;
        float bob = 0.012f;        // idle bob amplitude (blocks)
        float bobHz = 0.5f;
    }

    /** On/off and collapsed state of a folder of layers. */
    static final class Folder {
        boolean enabled = true;
        boolean collapsed = false;
        float motion = 1f;            // multiplier on movement sway for this folder's parts (0 = still)
        Audience show = new Audience();   // who the folder's parts show on (unless a part sets its own)
        React.Graph reactions;        // applies to every part of the folder, on top of each part's own
    }

    /**
     * Who a layer or folder is drawn on. Each part can be left unset ("Default"), in which case it
     * comes from the folder, and then from Settings > Visibility.
     */
    static final class Audience {
        ShowOn players;          // null = default
        List<String> names;      // player names for LISTED (null = default list)
        List<String> stands;     // armor stand names (null = default; empty = none)

        boolean isDefault() { return players == null && names == null && stands == null; }

        Map<String, Object> toJson() {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            if (players != null) m.put("players", players.name().toLowerCase(Locale.ROOT));
            if (names != null) m.put("names", new ArrayList<Object>(names));
            if (stands != null) m.put("stands", new ArrayList<Object>(stands));
            return m;
        }

        static Audience fromJson(Map<String, Object> m) {
            Audience a = new Audience();
            if (m.get("players") != null) a.players = enumOf(ShowOn.class, m.get("players"), ShowOn.SELF, "show.players");
            if (m.get("names") instanceof List<?> l) a.names = cleanNames(l);
            if (m.get("stands") instanceof List<?> l) a.stands = cleanNames(l);
            return a;
        }

        Audience copy() { return fromJson(toJson()); }

        private static List<String> cleanNames(List<?> l) {
            List<String> out = new ArrayList<>();
            for (Object o : l) if (o != null && !String.valueOf(o).isBlank()) out.add(String.valueOf(o).trim());
            return out;
        }
    }

    /** Who a layer shows on among players, after folder and Settings defaults. */
    ShowOn playersFor(Layer l) {
        if (l.show.players != null) return l.show.players;
        Folder f = l.folder == null ? null : folders.get(l.folder);
        if (f != null && f.show.players != null) return f.show.players;
        return showOn;
    }

    /** The names a "Listed players" layer shows on. */
    List<String> namesFor(Layer l) {
        if (l.show.names != null) return l.show.names;
        Folder f = l.folder == null ? null : folders.get(l.folder);
        if (f != null && f.show.names != null) return f.show.names;
        return players;
    }

    /** The armor stand names a layer shows on (empty = none). */
    List<String> standsFor(Layer l) {
        if (l.show.stands != null) return l.show.stands;
        Folder f = l.folder == null ? null : folders.get(l.folder);
        if (f != null && f.show.stands != null) return f.show.stands;
        return armorStands && armorStandName != null && !armorStandName.isBlank() ? List.of(armorStandName.trim()) : List.of();
    }

    /** Whether layer l shows on the player with this name (self = it's you). */
    boolean showsOnPlayer(Layer l, boolean self, String name) {
        return switch (playersFor(l)) {
            case SELF -> self;
            case ALL -> true;
            case OTHERS -> !self;
            case NOBODY -> false;
            case LISTED -> {
                if (name == null) yield false;
                for (String n : namesFor(l)) if (n.equalsIgnoreCase(name.trim())) yield true;
                yield false;
            }
        };
    }

    /** Whether layer l shows on an armor stand with this name tag. */
    boolean showsOnStand(Layer l, String standName) {
        if (standName == null) return false;
        for (String n : standsFor(l)) if (n.equalsIgnoreCase(standName.trim())) return true;
        return false;
    }

    /** True for a game resource id like "minecraft:textures/particle/flame.png" (not a file in the config folder). */
    static boolean isResourceId(String t) {
        return t != null && t.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }

    /** Motion strength for a layer: its folder's setting, or 1. */
    float motionOf(Layer l) {
        if (l.folder == null) return 1f;
        Folder f = folders.get(l.folder);
        return f == null ? 1f : f.motion;
    }

    /** Copy look and placement (not the model, part, texture, name or folder) from one layer to another. */
    static void copyStyle(Layer from, Layer to) {
        to.render = from.render;
        to.color = from.color;
        to.hue = from.hue;
        if (from.particles != null && to.particles != null) to.particles = from.particles.copy();
        to.fullbright = from.fullbright;
        to.anchor = from.anchor;
        to.offset = from.offset.clone();
        to.rotation = from.rotation.clone();
        to.scale = from.scale.clone();
        to.yUp = from.yUp;
        to.spin = from.spin;
        to.spinCenter = from.spinCenter;
        to.physics = from.physics;
        to.mirror = from.mirror;
        to.hideWhenFlying = from.hideWhenFlying;
        to.order = from.order;
    }

    /** One row group in the layer list: a folder with its members, or a single loose layer. */
    record Entry(String folder, List<Layer> members) {
        boolean isFolder() { return folder != null; }
    }

    boolean enabled = true;
    ShowOn showOn = ShowOn.SELF;
    List<String> players = new ArrayList<>();          // for ShowOn.LISTED
    List<String> meUuids = new ArrayList<>();          // players that also count as "me" (e.g. yourself in a Flashback replay)
    boolean armorStands = false;                       // also draw layers on armor stands named armorStandName
    String armorStandName = "Rainium";
    Privacy.Mode privacyMode = Privacy.Mode.INGAME;   // what replaces the account name in shown paths
    String privacyName = "";
    boolean autoUpdate = true;                         // check GitHub for updates once per launch
    boolean devUpdates = false;                        // also install dev builds (x.y.1+ pre-releases)
    boolean relay = true;                              // servers without Rainium: share what you wear on yourself through the relay
    String relayUrl = "";                              // the relay to use; empty for Rainium's own (RelayLink.DEFAULT_URL)
    boolean mirror = true;                             // on a sharing server: see yourself from the copy others get (ServerLink.mirrored)
    int captureSize = 2;                               // pictures/recordings: times the screen's resolution (1, 2 or 4)
    int captureFps = 120;                              // recording frame rate (30, 60 or 120)
    int captureSpin = 0;                               // turn the preview while recording: 0 off, 1 slow, 2 fast
    final Physics physics = new Physics();
    final LyricsSettings lyrics = new LyricsSettings();
    final List<Layer> layers = new ArrayList<>();
    final Map<String, Folder> folders = new java.util.LinkedHashMap<>();

    Folder folder(String name) { return folders.computeIfAbsent(name, k -> new Folder()); }

    /** Settings > Music and lyrics. Lyrics are off until switched on; looking lyrics up online is off until allowed. */
    static final class LyricsSettings {
        /** Scatter by word: each word on its own, no video. (Scatter by line is the ordinary panel, put in a scattered spot.) */
        boolean words() { return placement == 2 && scatterStyle != SCATTER_VIDEO; }
        /** On screen: the lyrics are drawn over the game like subtitles, not in the world. */
        boolean onScreen() { return placement == 3; }

        static final String[] PLACEMENT_KEYS = {"fixed", "follow", "scatter", "screen"};
        static final int FIGHT_SHOW = 0, FIGHT_DIM = 1, FIGHT_HIDE = 2;
        static final String[] FIGHT_KEYS = {"show", "dim", "hide"};
        static final String[] ALIGN_KEYS = {"center", "left", "right"};

        static final int SCATTER_TYPED = 0, SCATTER_WORDS = 1, SCATTER_VIDEO = 2;
        static final String[] SCATTER_STYLES = {"typed", "words", "video"};

        boolean enabled = false;
        boolean video = true;            // Music video (a lyric video, drawn in Java) or Simple
        boolean demo = false;            // play the built-in demo song instead of the computer's player
        String player = "any";           // "any", "spotify" or a player's name
        boolean online = false;          // look lyrics up on lrclib.net
        float offset = 0f;               // seconds; + shows lyrics later
        double sizePct = 100;            // size as a percentage; 100 is what "Medium" used to be. No upper or lower limit.
        int placement = 0;               // 0 Fixed: placed by the rules, then stays put. 1 Follow: beside the opponent, same angular size. 2 Scatter: each word on its own near the crosshair.
        double distance = 3.5;           // blocks in front of you where a line is placed (Fixed)
        double heightPct = 42;           // how high on the screen a line starts, % of half the screen height
        double sidePct = 50;             // how far to the left or right, % of half the screen width
        double opacityPct = 100;
        double floatPct = 100;           // how much it bobs; 0 holds still
        boolean keepOnScreen = true;     // shrink to fit the screen
        int scatterStyle = SCATTER_TYPED;   // Scatter: typed lines (Lyrics+ style), single words (as in 1.1.0), or the panel with the video
        int scatterColor = LyricsWords.COLOR_PEACH;   // Scatter's text colour (LyricsWords.COLOR_*)
        boolean scatterTyping = true;    // typed lines appear a letter at a time (off: the whole line at once)
        boolean scatterShrink = true;    // lines and words shrink as they go
        boolean scatterShadow = true;    // typed lines have a drop shadow
        boolean scatterFaceMe = false;   // typed lines keep turning to face you (off: they face where you were)
        int scatterRowChars = 18;        // the most characters in a row of a typed line
        double scatterSpreadPct = 100;   // how far from the crosshair lines and words land
        double scatterFadeSecs = 0.8;    // how long a line or word takes to go
        int scatterGradient = 0;         // which gradient (LyricsWords.GRADIENT_KEYS), when the colour is Gradient
        String scatterGradA = "", scatterGradB = "";   // the custom gradient's two ends, #rrggbb
        int scatterGradDir = LyricsWords.DIR_ACROSS;   // which way it runs (LyricsWords.DIR_KEYS)
        int scatterFont = 0;             // Scatter's font (LyricsWords.FONT_KEYS): Minecraft's by default
        boolean wallSafe = true;         // pulled in front of walls and lifted out of the ground, never inside the scenery
        int sideMode = 0;                // Fixed: 0 alternate left and right, 1 always left, 2 always right
        double gapPct = 0;               // Follow: extra space between the opponent and the panel, % of half the screen width
        double rollDeg = 0;              // tilt of the panel
        boolean facePlayer = false;      // the panel keeps turning to face you...
        double facePct = 100, faceSecs = 0;       // ...for this share of each line (100 = always) and/or this many seconds (0 = no limit)
        boolean followPlayer = false;    // the panel is carried along with you...
        double followPct = 100, followSecs = 0;   // ...for this share of each line and/or this many seconds
        boolean avoidEnemies = true;     // slide aside rather than cover the one you're fighting
        final java.util.Set<String> offLayouts = new java.util.TreeSet<>();   // layouts switched off
        boolean decor = true;            // rings, slashes, seal, brush circle...
        boolean frame = false;           // corner brackets round the picture
        boolean hud = false;             // title, timecode, progress line
        double speedPct = 100;           // speed of the ways in and out
        double backdropPct = 0;          // dim plate behind the lyrics
        double haloPct = 100;            // dark outline that keeps letters readable
        String font = "auto";            // auto (the style's own), sans, serif, mono
        String textColor = "";           // #rrggbb, blank for the style's
        String accentColor = "";
        final java.util.Set<String> offEnters = new java.util.TreeSet<>();
        final java.util.Set<String> offExits = new java.util.TreeSet<>();
        double ghostPct = 100;           // colour fringes
        double grainPct = 100;           // film grain and scanlines
        double fps = 12;                 // pictures per second
        boolean throughBlocks = true;    // never hidden behind blocks
        boolean chat = false;            // "Now playing" in your chat when the song changes
        boolean plainLyrics = true;      // songs with only unsynced lyrics: show them, paced over the song
        boolean pauseFade = true;        // fade out while the music is paused
        int fightMode = FIGHT_SHOW;      // while you're in a fight: show, dim or hide the lyrics
        boolean hideWithGui = false;     // hidden with the rest of the HUD (F1)
        // On screen
        double screenYPct = 80;          // where the sung line sits, % down the screen
        double screenXPct = 50;          // and across it (the line is aligned to this point)
        int screenAlign = 0;             // ALIGN_KEYS
        int screenContext = 1;           // lines shown before and after the sung one (0..3)
        boolean screenKaraoke = true;    // the sung part of the line is lit, the rest dimmed
        double screenBackdropPct = 35;   // dark band behind the lines
        boolean screenShadow = true;
        boolean screenSlide = true;      // lines slide up as the song moves on
        String style = "noir";           // style
        int seed = 1;                    // variation (each song mixes in its own)
        boolean motifs = true;           // Japanese motifs
        boolean newEffects = false;      // the effects added after its first version
        boolean holds = true, treatments = true, cameraMoves = true, screenFx = true, transitions = true;   // idle motion, text treatments, camera moves, screen effects, cut transitions

        /** The video's look from these settings. */
        LyricEngine.Look look() {
            int fk = switch (font) { case "sans" -> 0; case "serif" -> 1; case "mono" -> 2; default -> -1; };
            return new LyricEngine.Look(java.util.Set.copyOf(offLayouts), java.util.Set.copyOf(offEnters), java.util.Set.copyOf(offExits), decor, frame, hud,
                ghostPct, grainPct, fps, speedPct, backdropPct, haloPct, fk, textColor, accentColor,
                (holds ? 1 : 0) | (treatments ? 2 : 0) | (cameraMoves ? 4 : 0) | (screenFx ? 8 : 0) | (transitions ? 16 : 0));
        }
    }

    /** A layer is drawn when it and its folder (if any) are switched on. */
    boolean isActive(Layer l) {
        if (!l.enabled) return false;
        if (l.folder == null) return true;
        Folder f = folders.get(l.folder);
        return f == null || f.enabled;
    }

    /** Groups layers for display: a folder appears where its first member is, with all its members. */
    List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        java.util.Map<String, Entry> byFolder = new java.util.HashMap<>();
        for (Layer l : layers) {
            if (l.folder == null) { out.add(new Entry(null, new ArrayList<>(List.of(l)))); continue; }
            Entry e = byFolder.get(l.folder);
            if (e == null) { e = new Entry(l.folder, new ArrayList<>()); byFolder.put(l.folder, e); out.add(e); }
            e.members().add(l);
        }
        return out;
    }

    /** Rewrites the layer order from display entries (keeps each folder's members together). */
    void setOrder(List<Entry> entries) {
        layers.clear();
        for (Entry e : entries) layers.addAll(e.members());
    }

    /** Move a layer one step up/down: within its folder if it has one, otherwise among top-level rows. */
    boolean moveLayer(Layer l, int dir) {
        List<Entry> es = entries();
        if (l.folder != null) {
            for (Entry e : es) {
                if (!l.folder.equals(e.folder())) continue;
                int i = e.members().indexOf(l), j = i + dir;
                if (j < 0 || j >= e.members().size()) return false;
                java.util.Collections.swap(e.members(), i, j);
                setOrder(es);
                return true;
            }
            return false;
        }
        for (int i = 0; i < es.size(); i++) {
            if (!es.get(i).isFolder() && es.get(i).members().get(0) == l) return swapEntries(es, i, i + dir);
        }
        return false;
    }

    /** Move a whole folder one step up/down among top-level rows. */
    boolean moveFolder(String name, int dir) {
        List<Entry> es = entries();
        for (int i = 0; i < es.size(); i++) if (name.equals(es.get(i).folder())) return swapEntries(es, i, i + dir);
        return false;
    }

    private boolean swapEntries(List<Entry> es, int i, int j) {
        if (j < 0 || j >= es.size()) return false;
        java.util.Collections.swap(es, i, j);
        setOrder(es);
        return true;
    }

    List<Layer> members(String folder) {
        List<Layer> out = new ArrayList<>();
        for (Layer l : layers) if (folder.equals(l.folder)) out.add(l);
        return out;
    }

    /** Folder names in display order. */
    List<String> folderNames() {
        List<String> out = new ArrayList<>();
        for (Entry e : entries()) if (e.isFolder()) out.add(e.folder());
        return out;
    }

    /** "Name", or "Name 2", "Name 3"... if a folder with that name already has layers. */
    String uniqueFolderName(String base) {
        java.util.Set<String> used = new java.util.HashSet<>();
        for (Layer l : layers) if (l.folder != null) used.add(l.folder);
        if (!used.contains(base)) return base;
        for (int n = 2; ; n++) if (!used.contains(base + " " + n)) return base + " " + n;
    }

    /** Drop folder states that no layer uses any more. */
    void pruneFolders() {
        java.util.Set<String> used = new java.util.HashSet<>();
        for (Layer l : layers) if (l.folder != null) used.add(l.folder);
        folders.keySet().retainAll(used);
        for (String u : used) folder(u);
    }

    @SuppressWarnings("unchecked")
    static LayerConfig fromJson(Object root) {
        if (!(root instanceof Map)) throw new IllegalArgumentException("layers.json must be a JSON object");
        Map<String, Object> m = (Map<String, Object>) root;
        LayerConfig c = new LayerConfig();
        c.enabled = bool(m, "enabled", true);
        c.showOn = enumOf(ShowOn.class, m.get("show_on"), ShowOn.SELF, "show_on");
        if (m.get("players") instanceof List<?> pl) for (Object o : pl) if (o != null && !String.valueOf(o).isBlank()) c.players.add(String.valueOf(o).trim());
        if (m.get("me_uuids") instanceof List<?> ul) for (Object o : ul) { String u = o == null ? null : normalizeUuid(String.valueOf(o)); if (u != null && !c.meUuids.contains(u)) c.meUuids.add(u); }
        if (m.get("armor_stands") instanceof Map<?, ?> am) {
            if (am.get("enabled") instanceof Boolean b) c.armorStands = b;
            if (am.get("name") instanceof String n) c.armorStandName = n;
        }
        if (m.get("capture") instanceof Map<?, ?> cm) {
            if (cm.get("size") instanceof Number n) c.captureSize = n.intValue() >= 4 ? 4 : n.intValue() >= 2 ? 2 : 1;
            if (cm.get("fps") instanceof Number n) c.captureFps = n.intValue() >= 120 ? 120 : n.intValue() >= 60 ? 60 : 30;
            if (cm.get("spin") instanceof Number n) c.captureSpin = Math.max(0, Math.min(2, n.intValue()));
        }
        if (m.get("lyrics") instanceof Map<?, ?> lm) {
            LyricsSettings ly = c.lyrics;
            if (lm.get("enabled") instanceof Boolean b) ly.enabled = b;
            if (lm.get("mode") instanceof String s) ly.video = !s.equalsIgnoreCase("simple");
            if (lm.get("demo") instanceof Boolean b) ly.demo = b;
            if (lm.get("player") instanceof String s && !s.isBlank()) ly.player = s.trim();
            if (lm.get("online") instanceof Boolean b) ly.online = b;
            if (lm.get("offset") instanceof Number n) ly.offset = Math.max(-5f, Math.min(5f, n.floatValue()));
            if (lm.get("size") instanceof Number n && !(lm.get("size_percent") instanceof Number)) ly.sizePct = n.intValue() <= 0 ? 75 : n.intValue() == 1 ? 100 : 139;   // the old Small, Medium, Large
            if (lm.get("size_percent") instanceof Number n && n.doubleValue() > 0) ly.sizePct = n.doubleValue();
            if (lm.get("placement") instanceof String s) { ly.placement = 0; for (int i = 0; i < LyricsSettings.PLACEMENT_KEYS.length; i++) if (LyricsSettings.PLACEMENT_KEYS[i].equalsIgnoreCase(s)) ly.placement = i; }
            if (lm.get("distance") instanceof Number n && n.doubleValue() > 0) ly.distance = n.doubleValue();
            if (lm.get("height_percent") instanceof Number n) ly.heightPct = n.doubleValue();
            if (lm.get("side_percent") instanceof Number n) ly.sidePct = n.doubleValue();
            if (lm.get("opacity_percent") instanceof Number n) ly.opacityPct = n.doubleValue();
            if (lm.get("float_percent") instanceof Number n) ly.floatPct = n.doubleValue();
            if (lm.get("fit_to_screen") instanceof Boolean b) ly.keepOnScreen = b;
            if (lm.get("keep_out_of_walls") instanceof Boolean b) ly.wallSafe = b;
            if (lm.get("plain_lyrics") instanceof Boolean b) ly.plainLyrics = b;
            if (lm.get("fade_when_paused") instanceof Boolean b) ly.pauseFade = b;
            if (lm.get("in_a_fight") instanceof String f) for (int i = 0; i < LyricsSettings.FIGHT_KEYS.length; i++) if (LyricsSettings.FIGHT_KEYS[i].equalsIgnoreCase(f)) ly.fightMode = i;
            if (lm.get("hide_with_hud") instanceof Boolean b) ly.hideWithGui = b;
            if (lm.get("screen_y_percent") instanceof Number n) ly.screenYPct = n.doubleValue();
            if (lm.get("screen_x_percent") instanceof Number n) ly.screenXPct = n.doubleValue();
            if (lm.get("screen_align") instanceof String a) for (int i = 0; i < LyricsSettings.ALIGN_KEYS.length; i++) if (LyricsSettings.ALIGN_KEYS[i].equalsIgnoreCase(a)) ly.screenAlign = i;
            if (lm.get("screen_context_lines") instanceof Number n) ly.screenContext = Math.max(0, Math.min(3, n.intValue()));
            if (lm.get("screen_karaoke") instanceof Boolean b) ly.screenKaraoke = b;
            if (lm.get("screen_backdrop_percent") instanceof Number n) ly.screenBackdropPct = n.doubleValue();
            if (lm.get("screen_shadow") instanceof Boolean b) ly.screenShadow = b;
            if (lm.get("screen_slide") instanceof Boolean b) ly.screenSlide = b;
            if (Boolean.TRUE.equals(lm.get("scatter_lines"))) ly.scatterStyle = LyricsSettings.SCATTER_VIDEO;   // before 1.1.2
            if (lm.get("scatter_style") instanceof String st) for (int i = 0; i < LyricsSettings.SCATTER_STYLES.length; i++) if (LyricsSettings.SCATTER_STYLES[i].equalsIgnoreCase(st)) ly.scatterStyle = i;
            if (lm.get("scatter_color") instanceof String sc) for (int i = 0; i < LyricsWords.COLOR_KEYS.length; i++) if (LyricsWords.COLOR_KEYS[i].equalsIgnoreCase(sc)) ly.scatterColor = i;
            if (lm.get("scatter_typing") instanceof Boolean b) ly.scatterTyping = b;
            if (lm.get("scatter_shrink") instanceof Boolean b) ly.scatterShrink = b;
            if (lm.get("scatter_shadow") instanceof Boolean b) ly.scatterShadow = b;
            if (lm.get("scatter_face_me") instanceof Boolean b) ly.scatterFaceMe = b;
            if (lm.get("scatter_row_chars") instanceof Number n) ly.scatterRowChars = Math.max(6, Math.min(60, n.intValue()));
            if (lm.get("scatter_spread_percent") instanceof Number n) ly.scatterSpreadPct = Math.max(0, n.doubleValue());
            if (lm.get("scatter_fade_seconds") instanceof Number n) ly.scatterFadeSecs = Math.max(0.05, n.doubleValue());
            if (lm.get("scatter_gradient") instanceof String sg) for (int i = 0; i < LyricsWords.GRADIENT_KEYS.length; i++) if (LyricsWords.GRADIENT_KEYS[i].equalsIgnoreCase(sg)) ly.scatterGradient = i;
            if (lm.get("scatter_gradient_from") instanceof String a) ly.scatterGradA = a;
            if (lm.get("scatter_gradient_to") instanceof String b) ly.scatterGradB = b;
            if (lm.get("scatter_gradient_direction") instanceof String sd) for (int i = 0; i < LyricsWords.DIR_KEYS.length; i++) if (LyricsWords.DIR_KEYS[i].equalsIgnoreCase(sd)) ly.scatterGradDir = i;
            if (lm.get("scatter_font") instanceof String sf) for (int i = 0; i < LyricsWords.FONT_KEYS.length; i++) if (LyricsWords.FONT_KEYS[i].equalsIgnoreCase(sf)) ly.scatterFont = i;
            if (lm.get("side_mode") instanceof String sm) ly.sideMode = sm.equalsIgnoreCase("left") ? 1 : sm.equalsIgnoreCase("right") ? 2 : 0;
            if (lm.get("gap_percent") instanceof Number n) ly.gapPct = n.doubleValue();
            if (lm.get("roll_degrees") instanceof Number n) ly.rollDeg = n.doubleValue();
            if (lm.get("face_player") instanceof Boolean b) ly.facePlayer = b;
            if (lm.get("face_percent") instanceof Number n) ly.facePct = n.doubleValue();
            if (lm.get("face_seconds") instanceof Number n) ly.faceSecs = n.doubleValue();
            if (lm.get("follow_player") instanceof Boolean b) ly.followPlayer = b;
            if (lm.get("follow_percent") instanceof Number n) ly.followPct = n.doubleValue();
            if (lm.get("follow_seconds") instanceof Number n) ly.followSecs = n.doubleValue();
            if (lm.get("frame") instanceof Boolean b) ly.frame = b;
            if (lm.get("speed_percent") instanceof Number n && n.doubleValue() > 0) ly.speedPct = n.doubleValue();
            if (lm.get("backdrop_percent") instanceof Number n) ly.backdropPct = n.doubleValue();
            if (lm.get("halo_percent") instanceof Number n) ly.haloPct = n.doubleValue();
            if (lm.get("font") instanceof String fs && !fs.isBlank()) ly.font = fs.trim().toLowerCase(java.util.Locale.ROOT);
            if (lm.get("text_color") instanceof String cs) ly.textColor = cs.trim();
            if (lm.get("accent_color") instanceof String cs) ly.accentColor = cs.trim();
            if (lm.get("ways_in_off") instanceof List<?> l) { ly.offEnters.clear(); for (Object o : l) if (o instanceof String t) ly.offEnters.add(t); }
            if (lm.get("ways_out_off") instanceof List<?> l) { ly.offExits.clear(); for (Object o : l) if (o instanceof String t) ly.offExits.add(t); }
            if (lm.get("avoid_enemies") instanceof Boolean b) ly.avoidEnemies = b;
            if (lm.get("layouts_off") instanceof List<?> l) { ly.offLayouts.clear(); for (Object o : l) if (o instanceof String t) ly.offLayouts.add(t); }
            if (lm.get("decorations") instanceof Boolean b) ly.decor = b;
            if (lm.get("holds") instanceof Boolean b) ly.holds = b;
            if (lm.get("treatments") instanceof Boolean b) ly.treatments = b;
            if (lm.get("camera_moves") instanceof Boolean b) ly.cameraMoves = b;
            if (lm.get("screen_effects") instanceof Boolean b) ly.screenFx = b;
            if (lm.get("transitions") instanceof Boolean b) ly.transitions = b;
            if (lm.get("hud") instanceof Boolean b) ly.hud = b;
            if (lm.get("ghost_percent") instanceof Number n) ly.ghostPct = n.doubleValue();
            if (lm.get("grain_percent") instanceof Number n) ly.grainPct = n.doubleValue();
            if (lm.get("fps") instanceof Number n && n.doubleValue() > 0) ly.fps = n.doubleValue();
            if (lm.get("through_blocks") instanceof Boolean b) ly.throughBlocks = b;
            if (lm.get("chat") instanceof Boolean b) ly.chat = b;
            if (lm.get("style") instanceof String s && !s.isBlank()) ly.style = s.trim();
            if (lm.get("variation") instanceof Number n) ly.seed = n.intValue();
            if (lm.get("japanese_motifs") instanceof Boolean b) ly.motifs = b;
            if (lm.get("new_effects") instanceof Boolean b) ly.newEffects = b;
        }
        if (m.get("multiplayer") instanceof Map<?, ?> mm) {
            if (mm.get("relay") instanceof Boolean b) c.relay = b;
            if (mm.get("relay_url") instanceof String u) c.relayUrl = u.trim();
            if (mm.get("see_myself_as_others_do") instanceof Boolean b) c.mirror = b;
        }
        if (m.get("updates") instanceof Map<?, ?> um) {
            if (um.get("automatic") instanceof Boolean b) c.autoUpdate = b;
            if (um.get("dev_builds") instanceof Boolean b) c.devUpdates = b;
        }
        if (m.get("privacy") instanceof Map) {
            Map<String, Object> pm = (Map<String, Object>) m.get("privacy");
            Object mode = pm.get("name_in_paths");
            if (mode != null) {
                String ms = String.valueOf(mode).trim().toUpperCase(Locale.ROOT).replace("-", "_");
                c.privacyMode = ms.equals("CUSTOM") ? Privacy.Mode.CUSTOM : ms.equals("HIDDEN") ? Privacy.Mode.HIDDEN : Privacy.Mode.INGAME;
            }
            if (pm.get("custom_name") instanceof String cn) c.privacyName = cn;
        }
        if (m.get("physics") instanceof Map) {
            Map<String, Object> p = (Map<String, Object>) m.get("physics");
            Physics ph = c.physics;
            ph.stiffness = f(p, "stiffness", ph.stiffness);
            ph.damping = f(p, "damping", ph.damping);
            ph.lag = f(p, "lag", ph.lag);
            ph.maxLag = f(p, "max_lag", ph.maxLag);
            ph.yawLag = f(p, "yaw_lag", ph.yawLag);
            ph.maxYaw = f(p, "max_yaw", ph.maxYaw);
            ph.swayDeg = f(p, "sway_deg", ph.swayDeg);
            ph.swayHz = f(p, "sway_hz", ph.swayHz);
            ph.bob = f(p, "bob", ph.bob);
            ph.bobHz = f(p, "bob_hz", ph.bobHz);
        }
        if (m.get("folders") instanceof Map) {
            for (Map.Entry<String, Object> e : ((Map<String, Object>) m.get("folders")).entrySet()) {
                Folder f = c.folder(e.getKey());
                if (e.getValue() instanceof Map) {
                    Map<String, Object> fm = (Map<String, Object>) e.getValue();
                    f.enabled = bool(fm, "enabled", true);
                    f.collapsed = bool(fm, "collapsed", false);
                    f.motion = Math.max(0f, Math.min(5f, f(fm, "motion", 1f)));
                    if (fm.get("show") instanceof Map<?, ?> sm) f.show = Audience.fromJson((Map<String, Object>) sm);
                    if (fm.get("reactions") instanceof Map<?, ?> rm) { f.reactions = React.Graph.fromJson(rm); if (f.reactions.isEmpty()) f.reactions = null; }
                } else if (e.getValue() instanceof Boolean b) {
                    f.enabled = b;
                }
            }
        }
        Object ls = m.get("layers");
        if (!(ls instanceof List)) throw new IllegalArgumentException("\"layers\" must be an array");
        int n = 0;
        for (Object o : (List<Object>) ls) {
            n++;
            if (!(o instanceof Map)) throw new IllegalArgumentException("layer #" + n + " must be an object");
            Map<String, Object> lm = (Map<String, Object>) o;
            try {
                c.layers.add(layer(lm, n));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("layer #" + n + ": " + e.getMessage(), e);
            }
        }
        c.pruneFolders();
        return c;
    }

    @SuppressWarnings("unchecked")
    private static Layer layer(Map<String, Object> m, int n) {
        Layer l = new Layer();
        l.enabled = bool(m, "enabled", true);
        Object mesh = m.get("mesh");
        if (m.get("particles") instanceof Map<?, ?> pm) {
            l.particles = Particles.fromJson((Map<String, Object>) pm);
        } else {
            if (!(mesh instanceof String) || ((String) mesh).isBlank()) throw new IllegalArgumentException("\"mesh\" (file name) is required");
            l.mesh = (String) mesh;
        }
        Object g = m.get("groups");
        if (g == null) g = m.get("group");
        if (g instanceof String s && !s.equals("*")) l.groups = List.of(s);
        else if (g instanceof List) {
            l.groups = new ArrayList<>();
            for (Object x : (List<Object>) g) l.groups.add(String.valueOf(x));
            if (l.groups.contains("*")) l.groups = null;
        }
        l.texture = m.get("texture") instanceof String s && !s.isBlank() ? s : null;
        l.render = enumOf(Render.class, m.get("render"), Render.CUTOUT_NO_CULL, "render");
        l.color = color(m.get("color"));
        l.hue = Hue.normalize(f(m, "hue", 0f));
        l.fullbright = bool(m, "fullbright", false);
        l.anchor = enumOf(Anchor.class, m.get("anchor"), Anchor.BODY, "anchor");
        l.offset = vec3(m.get("offset"), 0f, "offset");
        l.rotation = vec3(m.get("rotation"), 0f, "rotation");
        l.scale = vec3(m.get("scale"), 1f, "scale");
        Object coords = m.get("coords");
        if (coords != null) {
            String cs = String.valueOf(coords).toLowerCase(Locale.ROOT);
            if (cs.equals("y_up") || cs.equals("yup") || cs.equals("blender") || cs.equals("gltf")) l.yUp = true;
            else if (!cs.equals("minecraft") && !cs.equals("model")) throw new IllegalArgumentException("coords must be \"minecraft\" or \"y_up\"");
        }
        l.spin = Math.max(-720f, Math.min(720f, f(m, "spin", 0f)));
        l.spinCenter = m.get("spin_center") instanceof String sc && (sc.startsWith("anchor:") || sc.startsWith("layer:")) ? sc : null;
        l.physics = bool(m, "physics", true);
        l.mirror = bool(m, "mirror", false);
        l.hideWhenFlying = bool(m, "hide_when_flying", false);
        if (m.get("show") instanceof Map<?, ?> sm) l.show = Audience.fromJson((Map<String, Object>) sm);
        if (m.get("order") instanceof Number x) l.order = x.intValue();
        l.label = m.get("name") instanceof String s ? s : "layer #" + n;
        l.folder = m.get("folder") instanceof String s && !s.isBlank() ? s : null;
        l.preset = m.get("preset") instanceof String s && !s.isBlank() ? s : null;
        if (m.get("reactions") instanceof Map<?, ?> rm) { l.reactions = React.Graph.fromJson(rm); if (l.reactions.isEmpty()) l.reactions = null; }
        return l;
    }

    static int color(Object o) {
        if (o == null) return 0xFFFFFFFF;
        if (o instanceof Number x) {
            long v = x.longValue();
            return (v & 0xFF000000L) == 0 ? (int) (v | 0xFF000000L) : (int) v;
        }
        if (o instanceof List<?> l && (l.size() == 3 || l.size() == 4)) {
            float[] c = new float[4];
            c[3] = 1f;
            for (int k = 0; k < l.size(); k++) c[k] = ((Number) l.get(k)).floatValue();
            boolean unit = c[0] <= 1 && c[1] <= 1 && c[2] <= 1 && c[3] <= 1;
            int[] b = new int[4];
            for (int k = 0; k < 4; k++) b[k] = Math.max(0, Math.min(255, Math.round(unit ? c[k] * 255f : c[k])));
            return (b[3] << 24) | (b[0] << 16) | (b[1] << 8) | b[2];
        }
        String s = String.valueOf(o).trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        long v = Long.parseLong(s, 16);
        if (s.length() <= 6) v |= 0xFF000000L;
        return (int) v;
    }

    private static float[] vec3(Object o, float def, String what) {
        if (o == null) return new float[]{def, def, def};
        if (o instanceof Number x) { float v = x.floatValue(); return new float[]{v, v, v}; }
        if (o instanceof List<?> l && l.size() == 3) {
            return new float[]{((Number) l.get(0)).floatValue(), ((Number) l.get(1)).floatValue(), ((Number) l.get(2)).floatValue()};
        }
        throw new IllegalArgumentException("\"" + what + "\" must be a number or [x, y, z]");
    }

    private static boolean bool(Map<String, Object> m, String k, boolean def) {
        Object o = m.get(k);
        return o instanceof Boolean b ? b : def;
    }

    private static float f(Map<String, Object> m, String k, float def) {
        Object o = m.get(k);
        return o instanceof Number x ? x.floatValue() : def;
    }

    private static <E extends Enum<E>> E enumOf(Class<E> cls, Object o, E def, String what) {
        if (o == null) return def;
        String s = String.valueOf(o).trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        try {
            return Enum.valueOf(cls, s);
        } catch (IllegalArgumentException e) {
            StringBuilder ok = new StringBuilder();
            for (E v : cls.getEnumConstants()) ok.append(ok.length() > 0 ? ", " : "").append(v.name().toLowerCase(Locale.ROOT));
            throw new IllegalArgumentException("\"" + what + "\" must be one of: " + ok);
        }
    }

    // ------------------------------------------------------------------ writing
    Map<String, Object> toJson() {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("enabled", enabled);
        m.put("show_on", showOn.name().toLowerCase(Locale.ROOT));
        if (!players.isEmpty()) m.put("players", new ArrayList<Object>(players));
        if (!meUuids.isEmpty()) m.put("me_uuids", new ArrayList<Object>(meUuids));
        Map<String, Object> as = new java.util.LinkedHashMap<>();
        as.put("enabled", armorStands);
        as.put("name", armorStandName);
        m.put("armor_stands", as);
        Map<String, Object> pv = new java.util.LinkedHashMap<>();
        pv.put("name_in_paths", privacyMode.name().toLowerCase(Locale.ROOT));
        if (privacyName != null && !privacyName.isBlank()) pv.put("custom_name", privacyName);
        m.put("privacy", pv);
        Map<String, Object> up = new java.util.LinkedHashMap<>();
        up.put("automatic", autoUpdate);
        up.put("dev_builds", devUpdates);
        m.put("updates", up);
        Map<String, Object> mp = new java.util.LinkedHashMap<>();
        mp.put("relay", relay);
        mp.put("relay_url", relayUrl);
        mp.put("see_myself_as_others_do", mirror);
        m.put("multiplayer", mp);
        Map<String, Object> ly = new java.util.LinkedHashMap<>();
        ly.put("enabled", lyrics.enabled);
        ly.put("mode", lyrics.video ? "video" : "simple");
        ly.put("demo", lyrics.demo);
        ly.put("player", lyrics.player);
        ly.put("online", lyrics.online);
        ly.put("offset", lyrics.offset);
        ly.put("size_percent", lyrics.sizePct);
        ly.put("placement", LyricsSettings.PLACEMENT_KEYS[Math.floorMod(lyrics.placement, LyricsSettings.PLACEMENT_KEYS.length)]);
        ly.put("distance", lyrics.distance);
        ly.put("height_percent", lyrics.heightPct);
        ly.put("side_percent", lyrics.sidePct);
        ly.put("opacity_percent", lyrics.opacityPct);
        ly.put("float_percent", lyrics.floatPct);
        ly.put("fit_to_screen", lyrics.keepOnScreen);
        ly.put("keep_out_of_walls", lyrics.wallSafe);
        ly.put("plain_lyrics", lyrics.plainLyrics);
        ly.put("fade_when_paused", lyrics.pauseFade);
        ly.put("in_a_fight", LyricsSettings.FIGHT_KEYS[Math.floorMod(lyrics.fightMode, 3)]);
        ly.put("hide_with_hud", lyrics.hideWithGui);
        ly.put("screen_y_percent", lyrics.screenYPct);
        ly.put("screen_x_percent", lyrics.screenXPct);
        ly.put("screen_align", LyricsSettings.ALIGN_KEYS[Math.floorMod(lyrics.screenAlign, 3)]);
        ly.put("screen_context_lines", lyrics.screenContext);
        ly.put("screen_karaoke", lyrics.screenKaraoke);
        ly.put("screen_backdrop_percent", lyrics.screenBackdropPct);
        ly.put("screen_shadow", lyrics.screenShadow);
        ly.put("screen_slide", lyrics.screenSlide);
        ly.put("scatter_style", LyricsSettings.SCATTER_STYLES[Math.floorMod(lyrics.scatterStyle, 3)]);
        ly.put("scatter_color", LyricsWords.COLOR_KEYS[Math.floorMod(lyrics.scatterColor, LyricsWords.COLOR_KEYS.length)]);
        ly.put("scatter_typing", lyrics.scatterTyping);
        ly.put("scatter_shrink", lyrics.scatterShrink);
        ly.put("scatter_shadow", lyrics.scatterShadow);
        ly.put("scatter_face_me", lyrics.scatterFaceMe);
        ly.put("scatter_row_chars", lyrics.scatterRowChars);
        ly.put("scatter_spread_percent", lyrics.scatterSpreadPct);
        ly.put("scatter_fade_seconds", lyrics.scatterFadeSecs);
        ly.put("scatter_gradient", LyricsWords.GRADIENT_KEYS[Math.floorMod(lyrics.scatterGradient, LyricsWords.GRADIENT_KEYS.length)]);
        ly.put("scatter_gradient_from", lyrics.scatterGradA);
        ly.put("scatter_gradient_to", lyrics.scatterGradB);
        ly.put("scatter_gradient_direction", LyricsWords.DIR_KEYS[Math.floorMod(lyrics.scatterGradDir, LyricsWords.DIR_KEYS.length)]);
        ly.put("scatter_font", LyricsWords.FONT_KEYS[Math.floorMod(lyrics.scatterFont, LyricsWords.FONT_KEYS.length)]);
        ly.put("side_mode", lyrics.sideMode == 1 ? "left" : lyrics.sideMode == 2 ? "right" : "alternate");
        ly.put("gap_percent", lyrics.gapPct);
        ly.put("roll_degrees", lyrics.rollDeg);
        ly.put("face_player", lyrics.facePlayer);
        ly.put("face_percent", lyrics.facePct);
        ly.put("face_seconds", lyrics.faceSecs);
        ly.put("follow_player", lyrics.followPlayer);
        ly.put("follow_percent", lyrics.followPct);
        ly.put("follow_seconds", lyrics.followSecs);
        ly.put("frame", lyrics.frame);
        ly.put("speed_percent", lyrics.speedPct);
        ly.put("backdrop_percent", lyrics.backdropPct);
        ly.put("halo_percent", lyrics.haloPct);
        ly.put("font", lyrics.font);
        ly.put("text_color", lyrics.textColor);
        ly.put("accent_color", lyrics.accentColor);
        ly.put("ways_in_off", new java.util.ArrayList<>(lyrics.offEnters));
        ly.put("ways_out_off", new java.util.ArrayList<>(lyrics.offExits));
        ly.put("avoid_enemies", lyrics.avoidEnemies);
        ly.put("layouts_off", new java.util.ArrayList<>(lyrics.offLayouts));
        ly.put("decorations", lyrics.decor);
        ly.put("holds", lyrics.holds);
        ly.put("treatments", lyrics.treatments);
        ly.put("camera_moves", lyrics.cameraMoves);
        ly.put("screen_effects", lyrics.screenFx);
        ly.put("transitions", lyrics.transitions);
        ly.put("hud", lyrics.hud);
        ly.put("ghost_percent", lyrics.ghostPct);
        ly.put("grain_percent", lyrics.grainPct);
        ly.put("fps", lyrics.fps);
        ly.put("through_blocks", lyrics.throughBlocks);
        ly.put("chat", lyrics.chat);
        ly.put("style", lyrics.style);
        ly.put("variation", lyrics.seed);
        ly.put("japanese_motifs", lyrics.motifs);
        ly.put("new_effects", lyrics.newEffects);
        m.put("lyrics", ly);
        Map<String, Object> cap = new java.util.LinkedHashMap<>();
        cap.put("size", captureSize);
        cap.put("fps", captureFps);
        cap.put("spin", captureSpin);
        m.put("capture", cap);
        Map<String, Object> p = new java.util.LinkedHashMap<>();
        p.put("stiffness", physics.stiffness); p.put("damping", physics.damping);
        p.put("lag", physics.lag); p.put("max_lag", physics.maxLag);
        p.put("yaw_lag", physics.yawLag); p.put("max_yaw", physics.maxYaw);
        p.put("sway_deg", physics.swayDeg); p.put("sway_hz", physics.swayHz);
        p.put("bob", physics.bob); p.put("bob_hz", physics.bobHz);
        m.put("physics", p);
        pruneFolders();
        if (!folders.isEmpty()) {
            Map<String, Object> fs = new java.util.LinkedHashMap<>();
            for (String name : folderNames()) {
                Folder f = folders.get(name);
                Map<String, Object> fm = new java.util.LinkedHashMap<>();
                fm.put("enabled", f.enabled);
                if (f.collapsed) fm.put("collapsed", true);
                if (f.motion != 1f) fm.put("motion", (double) f.motion);
                if (!f.show.isDefault()) fm.put("show", f.show.toJson());
                if (f.reactions != null && !f.reactions.isEmpty()) fm.put("reactions", f.reactions.toJson());
                fs.put(name, fm);
            }
            m.put("folders", fs);
        }
        List<Object> ls = new ArrayList<>();
        for (Layer l : layers) ls.add(l.toJson());
        m.put("layers", ls);
        return m;
    }

    /** The mesh layer with this name, preferring one in the same folder as `from`; null if none. */
    Layer findLayer(String label, Layer from) {
        Layer any = null;
        for (Layer o : layers) {
            if (o == from || o.isParticles() || !label.equals(o.label)) continue;
            if (java.util.Objects.equals(o.folder, from.folder)) return o;
            if (any == null) any = o;
        }
        return any;
    }

    Layer copyLayer(Layer l) {
        @SuppressWarnings("unchecked")
        Layer c = layer((Map<String, Object>) Json.parse(JsonWriter.write(l.toJson())), 0);
        return c;
    }

    /** Settings of a particle emitter layer. Sizes and distances in blocks, times in seconds. */
    static final class Particles {
        enum Shape { POINT, SPHERE, BOX, RING }
        enum When { ALWAYS, MOVING, STILL, SPEED }          // SPEED: more particles the faster you move
        enum Direction { UP, DOWN, OUT, BACK, FORWARD, RANDOM }

        Shape shape = Shape.SPHERE;
        float area = 0.25f;           // radius (sphere/ring) or half-size (box)
        float rate = 8f;              // particles per second
        When when = When.ALWAYS;
        float life = 1.5f;
        float size = 0.08f, endSize = 0.03f;
        float speed = 0.3f;
        Direction direction = Direction.UP;
        float spread = 30f;           // degrees of randomness around the direction
        float gravity = 0f;           // blocks/s², positive pulls down
        float drag = 0.5f;            // speed lost per second (fraction)
        float spin = 0f;              // degrees per second
        boolean fade = true;
        boolean follow = false;       // true: particles move with you; false: they stay where they spawned (a trail)
        boolean upright = false;      // true: every particle starts upright; false: at a random angle

        Map<String, Object> toJson() {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("shape", shape.name().toLowerCase(Locale.ROOT));
            m.put("area", (double) area);
            m.put("rate", (double) rate);
            m.put("when", when.name().toLowerCase(Locale.ROOT));
            m.put("life", (double) life);
            m.put("size", (double) size);
            m.put("end_size", (double) endSize);
            m.put("speed", (double) speed);
            m.put("direction", direction.name().toLowerCase(Locale.ROOT));
            m.put("spread", (double) spread);
            m.put("gravity", (double) gravity);
            m.put("drag", (double) drag);
            m.put("spin", (double) spin);
            m.put("fade", fade);
            m.put("follow", follow);
            if (upright) m.put("upright", true);
            return m;
        }

        static Particles fromJson(Map<String, Object> m) {
            Particles p = new Particles();
            p.shape = enumOf(Shape.class, m.get("shape"), Shape.SPHERE, "particles.shape");
            p.area = clamp(f(m, "area", p.area), 0f, 4f);
            p.rate = clamp(f(m, "rate", p.rate), 0f, 200f);
            p.when = enumOf(When.class, m.get("when"), When.ALWAYS, "particles.when");
            p.life = clamp(f(m, "life", p.life), 0.05f, 20f);
            p.size = clamp(f(m, "size", p.size), 0.005f, 2f);
            p.endSize = clamp(f(m, "end_size", p.endSize), 0f, 2f);
            p.speed = clamp(f(m, "speed", p.speed), 0f, 10f);
            p.direction = enumOf(Direction.class, m.get("direction"), Direction.UP, "particles.direction");
            p.spread = clamp(f(m, "spread", p.spread), 0f, 180f);
            p.gravity = clamp(f(m, "gravity", p.gravity), -20f, 20f);
            p.drag = clamp(f(m, "drag", p.drag), 0f, 10f);
            p.spin = clamp(f(m, "spin", p.spin), -720f, 720f);
            p.fade = bool(m, "fade", true);
            p.follow = bool(m, "follow", false);
            p.upright = bool(m, "upright", false);
            return p;
        }

        Particles copy() { return fromJson(toJson()); }

        private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    }

    /** A player UUID in its usual lower-case dashed form, from any spelling with or without dashes; null if it isn't one. */
    static String normalizeUuid(String s) {
        if (s == null) return null;
        String hex = s.trim().toLowerCase(Locale.ROOT).replace("-", "");
        if (!hex.matches("[0-9a-f]{32}")) return null;
        return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-" + hex.substring(12, 16) + "-" + hex.substring(16, 20) + "-" + hex.substring(20);
    }

    static Layer newParticleLayer(String name) {
        Layer l = new Layer();
        l.particles = new Particles();
        l.label = name;
        l.render = Render.TRANSLUCENT_EMISSIVE;
        l.fullbright = true;
        l.texture = "minecraft:textures/particle/glitter_7.png";
        l.offset = new float[]{0f, 0.35f, 0.15f};
        return l;
    }

    static Layer newLayer(String mesh) {
        Layer l = new Layer();
        l.mesh = mesh;
        l.label = mesh.replaceAll("\\.json$", "");
        return l;
    }
}
