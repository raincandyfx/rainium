package io.github.raincandyfx.rainium;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Player render layer that draws arbitrary meshes from config/rainium. Same technique as
 * a hand-built wing renderer: push the pose, attach to the body, then stream each quad's
 * vertices straight into the vertex consumer via submitCustomGeometry.
 */
public final class MeshRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final int FULL_BRIGHT = 0xF000F0;
    private final Sway sway = new Sway();
    private static final LayerConfig NO_CONFIG = new LayerConfig();
    private final Sway previewSway = new Sway();

    public MeshRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        Assets.State st = RainiumClient.ASSETS.current();
        Assets.Resolved preview = RainiumClient.ASSETS.preview();
        if (preview != null && !(Minecraft.getInstance().gui.screen() instanceof RainiumScreen)) {
            RainiumClient.ASSETS.clearPreview();   // editor closed while importing
            preview = null;
        }
        if (state.isInvisible) return;
        boolean editorPreview = state == RainiumScreen.previewState;   // the player drawn inside the editor
        boolean self = Self.is(state.id, st != null ? st.config() : NO_CONFIG);   // the local player, a player listed as "also me", or the recorded player in a replay
        // On a server that runs Rainium, each player wears only what the server says they wear: their own
        // outfit (the layers they show on themselves) and the server's cosmetics. Your layers set to show on
        // other people don't draw on them there; on any other server everything is as before.
        boolean shared = ServerLink.active() && !editorPreview;
        java.util.List<NetProtocol.Worn> worn = shared ? ServerLink.wornBy(uuidOf(state.id, self)) : java.util.List.of();
        if (shared && !self) {
            drawWorn(ps, collector, light, state, worn, true, null);
            return;
        }
        if (shared && isLocalPlayer(state.id) && ServerLink.mirrored()) {   // you, as everyone else's game draws you
            drawWorn(ps, collector, light, state, worn, true, null);
            return;
        }
        if (shared && !ServerLink.ownAllowed()) {   // this server turned your own cosmetics off: only what it gives you shows
            if (!worn.isEmpty()) drawWorn(ps, collector, light, state, worn, false, null);
            return;
        }
        if (st == null) return;
        java.util.List<Assets.Resolved> layers = st.config().enabled ? st.layers() : java.util.List.<Assets.Resolved>of();
        if (preview != null) { layers = new java.util.ArrayList<>(layers); layers.add(preview); }   // the list is only copied when there's something to add
        if (layers.isEmpty()) {
            if (!worn.isEmpty()) drawWorn(ps, collector, light, state, worn, false, null);
            return;
        }
        String[] name = {null};   // looked up only if a layer needs it

        Sway.Pose sp = Sway.Pose.REST;
        if (st.anyPhysics() || preview != null) {
            sp = (editorPreview ? previewSway : sway).sample(state.id, state.ageInTicks / 20.0, state.x, state.y, state.z, state.bodyRot,
                st.config().physics, System.nanoTime() / 1e9);
        }
        int hurtOverlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
        Bones bones = bones();

        for (Assets.Resolved r : layers) {
            LayerConfig.Layer l = r.cfg();
            if (l.hideWhenFlying && state.isFallFlying) continue;
            if (!editorPreview && r != preview) {   // the editor's preview shows everything you're working on
                LayerConfig cfg = st.config();
                if (cfg.playersFor(l) == LayerConfig.ShowOn.LISTED && name[0] == null) name[0] = entityName(state.id);
                if (!cfg.showsOnPlayer(l, self, name[0])) continue;
            }
            submitAll(ps, collector, light, hurtOverlay, bones, sp, st, r, new Where("p" + state.id + (editorPreview ? "e" : ""), state.x, state.y, state.z, editorPreview, state.id));
        }
        if (!worn.isEmpty()) drawWorn(ps, collector, light, state, worn, false, st.anyPhysics() ? sp : null);   // the server's cosmetics on you
    }

    /** The parent model's bones, for attaching layers. */
    private Bones bones() {
        PlayerModel model = getParentModel();
        return (p, anchor) -> {
            switch (anchor) {
                case BODY -> model.body.translateAndRotate(p);
                case HEAD -> model.head.translateAndRotate(p);
                case LEFT_ARM -> model.leftArm.translateAndRotate(p);
                case RIGHT_ARM -> model.rightArm.translateAndRotate(p);
                case LEFT_LEG -> model.leftLeg.translateAndRotate(p);
                case RIGHT_LEG -> model.rightLeg.translateAndRotate(p);
                case ROOT -> { }
            }
        };
    }

    /**
     * Draws what the server says a player wears: their own outfit (unless own is false: that's you,
     * already drawn from your own layers) and the server's cosmetics. Each is drawn whole: everything in
     * it was chosen to show on its wearer. Outfits still downloading are skipped until they arrive.
     */
    private void drawWorn(PoseStack ps, SubmitNodeCollector collector, int light, AvatarRenderState state, java.util.List<NetProtocol.Worn> worn, boolean own, Sway.Pose known) {
        int hurtOverlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
        Bones bones = null;
        Sway.Pose sp = known;
        for (NetProtocol.Worn w : worn) {
            if (!own && w.kind() == NetProtocol.KIND_OWN) continue;
            Assets.State os = RemoteOutfits.state(w.hash());
            if (os == null) continue;
            if (bones == null) bones = bones();
            if (sp == null && os.anyPhysics())
                sp = sway.sample(state.id, state.ageInTicks / 20.0, state.x, state.y, state.z, state.bodyRot, os.config().physics, System.nanoTime() / 1e9);
            Sway.Pose use = os.anyPhysics() && sp != null ? sp : Sway.Pose.REST;
            String key = "p" + state.id + "#" + w.hash().substring(0, 12);
            for (Assets.Resolved r : os.layers()) {
                if (r.cfg().hideWhenFlying && state.isFallFlying) continue;
                submitAll(ps, collector, light, hurtOverlay, bones, use, os, r, new Where(key, state.x, state.y, state.z, false, state.id));
            }
        }
    }

    private static boolean isLocalPlayer(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getId() == entityId;
    }

    /** The UUID of the player drawn (yours when it's you). */
    private static java.util.UUID uuidOf(int entityId, boolean self) {
        Minecraft mc = Minecraft.getInstance();
        if (self && mc.player != null && mc.player.getId() == entityId) return mc.player.getUUID();
        if (mc.level == null) return null;
        net.minecraft.world.entity.Entity e = mc.level.getEntity(entityId);
        return e == null ? null : e.getUUID();
    }

    /** Moves the pose to an attachment point of the model being drawn. */
    interface Bones { void apply(PoseStack ps, LayerConfig.Anchor anchor); }

    /** Which entity is being drawn (for particle emitters): a key, its position, and whether it's the editor's preview. */
    record Where(String key, double x, double y, double z, boolean preview, int entityId) {}

    /** What the layer's reactions (and its folder's) do to it right now on this wearer. */
    static React.Mods reactions(Assets.State st, Assets.Resolved r, Where where) {
        LayerConfig.Layer l = r.cfg();
        LayerConfig.Folder f = l.folder == null ? null : st.config().folders.get(l.folder);
        boolean own = l.reactions != null && l.reactions.enabled && !l.reactions.isEmpty();
        boolean fold = f != null && f.reactions != null && f.reactions.enabled && !f.reactions.isEmpty();
        if (!own && !fold) return React.Mods.NONE;
        try {
            React.Wearer w = where.entityId() >= 0 ? ReactSensors.wearer(where.entityId()) : React.NOBODY;
            String wk = where.entityId() >= 0 ? ReactSensors.key(where.entityId()) : where.key();
            long now = System.nanoTime();
            React.Mods m = new React.Mods();
            if (fold) m.add(React.eval(wk, React.folderKey(l.folder), f.reactions, w, now));
            if (own) m.add(React.eval(wk, React.layerKey(l), l.reactions, w, now));
            return m;
        } catch (RuntimeException e) {   // a broken graph never stops the player being drawn
            return React.Mods.NONE;
        }
    }

    static void submitAll(PoseStack ps, SubmitNodeCollector collector, int light, int hurtOverlay, Bones bones, Sway.Pose sp,
                          Assets.State st, Assets.Resolved r, Where where) {
        LayerConfig.Layer l = r.cfg();
        React.Mods m = reactions(st, r, where);
        if (m.hidden() && !l.isParticles()) return;
        if (l.anchor.limb()) {
            // On an arm or leg, "Mirrored copy" means a copy on the opposite limb.
            submitLayer(ps, collector, light, hurtOverlay, bones, sp, st, r, l.anchor, MIRROR_NONE, where, m);
            if (l.mirror) submitLayer(ps, collector, light, hurtOverlay, bones, sp, st, r, l.anchor.opposite(), MIRROR_LIMB, where, m);
        } else if (l.isParticles() && l.mirror) {
            // a mirrored emitter is a second emitter on the other side
            submitLayer(ps, collector, light, hurtOverlay, bones, sp, st, r, l.anchor, MIRROR_NONE, where, m);
            submitLayer(ps, collector, light, hurtOverlay, bones, sp, st, r, l.anchor, MIRROR_LIMB, where, m);
        } else {
            submitLayer(ps, collector, light, hurtOverlay, bones, sp, st, r, l.anchor, l.mirror ? MIRROR_BOTH : MIRROR_NONE, where, m);
        }
    }

    private static final java.util.Map<Mesh.Group, float[]> boundsCache = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Centre of the box around the layer's parts, in mesh coordinates (so a mesh whose origin is not its middle still turns about its middle). */
    private static float[] meshCentre(Mesh.Group[] groups) {
        float[] mn = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, mx = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (Mesh.Group g : groups) {
            float[] b = boundsCache.computeIfAbsent(g, k -> {
                float[] v = k.v();
                float[] r = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
                for (int i = 0; i + 2 < v.length; i += Mesh.STRIDE) {
                    for (int c = 0; c < 3; c++) { r[c] = Math.min(r[c], v[i + c]); r[3 + c] = Math.max(r[3 + c], v[i + c]); }
                }
                return r;
            });
            for (int c = 0; c < 3; c++) { mn[c] = Math.min(mn[c], b[c]); mx[c] = Math.max(mx[c], b[3 + c]); }
        }
        if (mn[0] > mx[0]) return new float[3];
        return new float[]{(mn[0] + mx[0]) / 2, (mn[1] + mx[1]) / 2, (mn[2] + mx[2]) / 2};
    }

    /**
     * Where the layer spins around, in the frame the layer is being placed in (before its anchor is applied).
     * "Itself" and "layer" mean the middle of that layer's model (not its origin, which an imported model may
     * have somewhere else); an anchor means that body part's origin.
     */
    private static org.joml.Vector3f spinCentre(PoseStack ps, Bones bones, Assets.State st, Assets.Resolved r, LayerConfig.Anchor own) {
        LayerConfig.Layer l = r.cfg();
        Assets.Resolved target = r;
        LayerConfig.Anchor a = own;
        String sc = l.spinCenter;
        boolean anchorOnly = false;
        if (sc != null && sc.startsWith("anchor:")) {
            try { a = LayerConfig.Anchor.valueOf(sc.substring(7).toUpperCase(java.util.Locale.ROOT)); anchorOnly = true; }
            catch (IllegalArgumentException ignored) { }
        } else if (sc != null && sc.startsWith("layer:")) {
            LayerConfig.Layer o = st.config().findLayer(sc.substring(6), l);
            if (o != null) for (Assets.Resolved q : st.layers()) if (q.cfg() == o) { target = q; a = o.anchor; break; }
        }
        LayerConfig.Layer t = target.cfg();
        org.joml.Matrix4f base = new org.joml.Matrix4f(ps.last().pose());
        ps.pushPose();
        bones.apply(ps, a);
        float[] m = new float[3];
        if (!anchorOnly) {
            ps.translate(t.offset[0], t.offset[1], t.offset[2]);
            if (t.rotation[0] != 0) ps.rotateDegrees(Axis.XP, t.rotation[0]);
            if (t.rotation[1] != 0) ps.rotateDegrees(Axis.YP, t.rotation[1]);
            if (t.rotation[2] != 0) ps.rotateDegrees(Axis.ZP, t.rotation[2]);
            ps.scale(t.scale[0], t.scale[1], t.scale[2]);
            if (t.yUp) ps.rotateDegrees(Axis.XP, 180f);
            m = meshCentre(target.groups());
        }
        org.joml.Vector3f p = ps.last().pose().transformPosition(new org.joml.Vector3f(m[0], m[1], m[2]));
        ps.popPose();
        return base.invert().transformPosition(p);
    }

    private static final int MIRROR_NONE = 0, MIRROR_BOTH = 1, MIRROR_LIMB = 2;

    private static void submitLayer(PoseStack ps, SubmitNodeCollector collector, int light, int hurtOverlay, Bones bones, Sway.Pose sp,
                                    Assets.State st, Assets.Resolved r, LayerConfig.Anchor anchor, int mirrorMode, Where where, React.Mods m) {
        LayerConfig.Layer l = r.cfg();
        ps.pushPose();
        if (l.physics) {
            float k = st.config().motionOf(l);   // per-folder motion strength
            if (k != 0f) {
                ps.translate(sp.x() * k, sp.y() * k, sp.z() * k);
                ps.rotateDegrees(Axis.YP, sp.yawDeg() * k);
            }
        }
        if ((l.spin != 0 || m.spin != 0) && !l.isParticles()) {   // turn around an upright axis through the spin centre (itself, an anchor or another layer)
            double secs = (where.preview() ? Recorder.previewNanos() : System.nanoTime()) / 1e9;
            org.joml.Vector3f c = spinCentre(ps, bones, st, r, anchor);
            ps.translate(c.x, c.y, c.z);
            ps.rotateDegrees(Axis.YP, (float) ((secs * l.spin + m.spin) % 360.0));
            ps.translate(-c.x, -c.y, -c.z);
        }
        bones.apply(ps, anchor);
        // The copy on the opposite limb is the layer reflected left/right: reflect the layer's own
        // placement here and its vertices in emit (two reflections, so faces keep their winding).
        if (mirrorMode == MIRROR_LIMB) ps.scale(-1f, 1f, 1f);
        ps.translate(l.offset[0] + m.offset[0], l.offset[1] + m.offset[1], l.offset[2] + m.offset[2]);
        float rx = l.rotation[0] + m.rotation[0], ry = l.rotation[1] + m.rotation[1], rz = l.rotation[2] + m.rotation[2];
        if (rx != 0) ps.rotateDegrees(Axis.XP, rx);
        if (ry != 0) ps.rotateDegrees(Axis.YP, ry);
        if (rz != 0) ps.rotateDegrees(Axis.ZP, rz);
        if (!l.isParticles()) {
            ps.scale(l.scale[0] * m.scale, l.scale[1] * m.scale, l.scale[2] * m.scale);
            if (l.yUp) ps.rotateDegrees(Axis.XP, 180f); // Y-up/front +Z  ->  model space (Y down, back +Z)
        }

        boolean emissive = l.render == LayerConfig.Render.EMISSIVE || l.render == LayerConfig.Render.TRANSLUCENT_EMISSIVE;
        int lightValue = (l.fullbright || emissive) ? FULL_BRIGHT : m.glow > 0 ? brighter(light, m.glow) : light;
        int overlay = emissive ? OverlayTexture.NO_OVERLAY : hurtOverlay;
        int order = l.order >= 0 ? l.order : defaultOrder(l.render);
        final Mesh.Group[] groups = r.groups();
        // Hue recolours the texture itself; the layer's colour (its tint) only follows the hue when the
        // texture can't be recoloured (Minecraft's own textures, or no texture)
        boolean recoloured = l.texture != null && !LayerConfig.isResourceId(l.texture);
        int baseColor = l.hue == 0 || recoloured ? l.color : Hue.rotateArgb(l.color, l.hue);
        LayerConfig.Render style = l.render;
        if (m.any) {
            baseColor = m.color(baseColor);
            int a = baseColor >>> 24;
            if (a < 255) {   // fading: draw see-through (cut-out styles can't be), or darken an additive glow
                if (style == LayerConfig.Render.CUTOUT || style == LayerConfig.Render.CUTOUT_NO_CULL) style = LayerConfig.Render.TRANSLUCENT;
                else if (style == LayerConfig.Render.EMISSIVE) baseColor = 0xFF000000 | React.mix(0, baseColor & 0xFFFFFF, a / 255f);
            }
        }
        final int color = baseColor;
        if (l.isParticles()) {
            String key = where.key() + "|" + st.config().layers.indexOf(l) + "|" + anchor + "|" + mirrorMode;   // survives saves (layers are rebuilt on each)
            ParticleFx.submit(key, l, ps, where.preview(), where.x(), where.y(), where.z(), collector, order, renderType(style, r.texture()), color, lightValue, overlay, m);
            ps.popPose();
            return;
        }
        SubmitNodeCollector.CustomGeometryRenderer geo = (pose, vc) -> emit(groups, pose, vc, color, lightValue, overlay, mirrorMode);
        OrderedSubmitNodeCollector target = order == 0 ? collector : collector.order(order);
        target.submitCustomGeometry(ps, renderType(style, r.texture()), geo);
        ps.popPose();
    }

    /** Packed light moved towards full brightness by k (0..1). */
    private static int brighter(int light, float k) {
        int block = (light >> 4) & 0xF, sky = (light >> 20) & 0xF;
        block = Math.round(block + (15 - block) * k);
        sky = Math.round(sky + (15 - sky) * k);
        return (block << 4) | (sky << 20);
    }

    /** The name of the entity with this id, or null. */
    private static String entityName(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return mc.player != null && mc.player.getId() == id ? mc.player.getName().getString() : null;
        net.minecraft.world.entity.Entity e = mc.level.getEntity(id);
        return e == null ? null : e.getName().getString();
    }

    private static int defaultOrder(LayerConfig.Render r) {
        return switch (r) {
            case CUTOUT, CUTOUT_NO_CULL -> 0;
            case TRANSLUCENT, TRANSLUCENT_CULL -> 1;
            case EMISSIVE, TRANSLUCENT_EMISSIVE -> 2;
        };
    }

    private static RenderType renderType(LayerConfig.Render r, Identifier tex) {
        return switch (r) {
            case CUTOUT -> RenderTypes.entityCutout(tex);
            case CUTOUT_NO_CULL -> RenderTypes.armorCutoutNoCull(tex);
            case TRANSLUCENT -> RenderTypes.entityTranslucent(tex);
            case TRANSLUCENT_CULL -> RenderTypes.entityTranslucentCull(tex);
            case EMISSIVE -> RenderTypes.eyes(tex);
            case TRANSLUCENT_EMISSIVE -> RenderTypes.entityTranslucentEmissive(tex);
        };
    }

    static void emit(Mesh.Group[] groups, PoseStack.Pose pose, VertexConsumer vc, int color, int light, int overlay, int mirrorMode) {
        for (Mesh.Group g : groups) {
            if (mirrorMode == MIRROR_LIMB) { emitGroup(g, pose, vc, color, light, overlay, -1f, false); continue; }
            emitGroup(g, pose, vc, color, light, overlay, 1f, false);
            if (mirrorMode == MIRROR_BOTH) emitGroup(g, pose, vc, color, light, overlay, -1f, true);
        }
    }

    private static void emitGroup(Mesh.Group g, PoseStack.Pose pose, VertexConsumer vc, int color, int light, int overlay, float sx, boolean reverse) {
        float[] v = g.v();
        int[] q = g.q();
        for (int k = 0; k < q.length; k += 4) {
            if (reverse) {
                for (int j = 3; j >= 0; j--) vertex(v, q[k + j], pose, vc, color, light, overlay, sx);
            } else {
                for (int j = 0; j < 4; j++) vertex(v, q[k + j], pose, vc, color, light, overlay, sx);
            }
        }
    }

    private static void vertex(float[] v, int idx, PoseStack.Pose pose, VertexConsumer vc, int color, int light, int overlay, float sx) {
        int o = idx * Mesh.STRIDE;
        vc.addVertex(pose, v[o] * sx, v[o + 1], v[o + 2])
          .setColor(color)
          .setUv(v[o + 3], v[o + 4])
          .setOverlay(overlay)
          .setLight(light)
          .setNormal(pose, v[o + 5] * sx, v[o + 6], v[o + 7]);
    }
}
