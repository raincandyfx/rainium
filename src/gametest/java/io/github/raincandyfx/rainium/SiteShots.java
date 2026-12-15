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
            sp.getClientWorld().waitForChunksRender();
            ctx.waitTicks(60);

            AtomicReference<RainiumScreen> ed = new AtomicReference<>();
            ctx.setScreen(() -> { RainiumScreen s = new RainiumScreen(); ed.set(s); return s; });
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> {
                Object host = field(RainiumScreen.class, "tutorialHost").get(ed.get());
                call(host, "ensureParticle");
                call(host, "ensureHalo");
                call(host, "selectHalo");
            });
            ctx.getInput().setCursorPos(1915, 1075);
            ctx.waitTicks(60);
            ctx.takeScreenshot("editor");

            ctx.runOnClient(mc -> call(field(RainiumScreen.class, "tutorialHost").get(ed.get()), "openReactions"));
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> {
                Screen s = mc.gui.screen();
                Object host = field(ReactScreen.class, "tourHost").get(s);
                call(host, "enter", "reactExample");
            });
            ctx.waitTicks(40);
            ctx.takeScreenshot("reactions");
            ctx.runOnClient(mc -> {
                Object host = field(ReactScreen.class, "tourHost").get(mc.gui.screen());
                call(host, "enter", "selectAction");
            });
            ctx.waitTicks(20);
            ctx.takeScreenshot("reactions_action");
            ctx.setScreen(() -> null);
        }
    }

    private static void quietTutorial() throws Exception {
        field(Tutorial.class, "done").setBoolean(null, true);
        try { field(Tutorial.class, "promptedThisSession").setBoolean(null, true); } catch (NoSuchFieldException e) { }
        Field mode = field(Tutorial.class, "mode");
        for (Object c : mode.getType().getEnumConstants()) if (((Enum<?>) c).name().equals("NONE")) mode.set(null, c);
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void call(Object o, String name, Object... args) throws Exception {
        for (Method m : o.getClass().getInterfaces()[0].getDeclaredMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                m.invoke(o, args);
                return;
            }
        }
        throw new NoSuchMethodException(name);
    }
}
