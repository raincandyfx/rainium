package io.github.raincandyfx.rainium;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Opens the real editor and the reactions screen and takes screenshots of them for the website. */
public class SiteShots implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> quietTutorial());
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.runOnClient(mc -> mc.options.guiScale().set(3));
        ctx.waitTicks(5);
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(120);

            AtomicReference<RainiumScreen> ed = new AtomicReference<>();
            ctx.setScreen(() -> { RainiumScreen s = new RainiumScreen(); ed.set(s); return s; });
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> {
                Object host = get(RainiumScreen.class, "tutorialHost", ed.get());
                call(host, "ensureParticle");
                call(host, "ensureHalo");
                call(host, "selectHalo");
            });
            ctx.getInput().setCursorPos(1915, 1075);
            ctx.waitTicks(60);
            ctx.takeScreenshot("editor");

            ctx.runOnClient(mc -> call(get(RainiumScreen.class, "tutorialHost", ed.get()), "openReactions"));
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> {
                Screen s = mc.gui.screen();
                Object host = get(ReactScreen.class, "tourHost", s);
                call(host, "enter", "reactExample");
            });
            ctx.waitTicks(40);
            ctx.takeScreenshot("reactions");
            ctx.runOnClient(mc -> {
                Object host = get(ReactScreen.class, "tourHost", mc.gui.screen());
                call(host, "enter", "selectAction");
            });
            ctx.waitTicks(20);
            ctx.takeScreenshot("reactions_action");
            ctx.setScreen(() -> null);

            // Lyrics in Scatter mode: two lines, one on each side. Each line lands near where you look when it
            // starts, so look left for the first line (demo song 0 s) and right for the second (3.4 s), then face
            // forward again for the picture.
            float[] yaw0 = new float[1];
            ctx.runOnClient(mc -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);   // lines are placed from the eyes, then the shot is from behind
                yaw0[0] = mc.player.getYRot();
                look(mc, yaw0[0] - 42);
                LayerConfig.LyricsSettings ly = RainiumClient.ASSETS.editable().lyrics;
                ly.placement = 2;
                ly.scatterSpreadPct = 35;
                ly.sizePct = 150;
                ly.scatterFadeSecs = 4.0;
                ly.scatterShrink = false;
                ly.video = true;
                ly.demo = true;
                ly.enabled = true;   // the demo song starts on the next tick, at 0 s
            });
            // Wait on the demo song's own clock (it loops every 15 s): line 1 at 0 s, line 2 at 3.4 s
            ctx.waitFor(mc -> NowPlaying.demo && song() >= 0.5 && song() < 3.0);
            ctx.waitFor(mc -> song() >= 3.0 && song() < 3.4);
            ctx.runOnClient(mc -> look(mc, yaw0[0] + 42));
            ctx.waitFor(mc -> song() >= 3.9 && song() < 6.0);
            ctx.runOnClient(mc -> { look(mc, yaw0[0]); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK); });
            ctx.waitTicks(4);
            for (int i = 0; i < 20; i++) { ctx.takeScreenshot("scatter_" + i); ctx.waitTicks(4); }
        }
    }

    private static double song() { return NowPlaying.demo ? NowPlaying.demoTrack().position() : -1; }

    private static void look(Minecraft mc, float yaw) {
        mc.player.setYRot(yaw);
        mc.player.yRotO = yaw;
        mc.player.setYHeadRot(yaw);
        mc.player.setYBodyRot(yaw);
        mc.player.setXRot(0);
        mc.player.xRotO = 0;
    }

    private static void quietTutorial() {
        try {
            field(Tutorial.class, "done").setBoolean(null, true);
            try { field(Tutorial.class, "promptedThisSession").setBoolean(null, true); } catch (RuntimeException e) { }
            Field mode = field(Tutorial.class, "mode");
            for (Object c : mode.getType().getEnumConstants()) if (((Enum<?>) c).name().equals("NONE")) mode.set(null, c);
        } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
    }

    private static Field field(Class<?> c, String name) {
        try {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) { throw new RuntimeException(e); }
    }

    private static Object get(Class<?> c, String name, Object o) {
        try { return field(c, name).get(o); } catch (IllegalAccessException e) { throw new RuntimeException(e); }
    }

    private static void call(Object o, String name, Object... args) {
        try {
            for (Method m : o.getClass().getInterfaces()[0].getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                    m.setAccessible(true);
                    m.invoke(o, args);
                    return;
                }
            }
        } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
        throw new RuntimeException("no method " + name);
    }
}
