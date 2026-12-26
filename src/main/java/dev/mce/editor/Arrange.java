package dev.mce.editor;

import dev.mce.client.look.LookFiles;
import dev.mce.client.look.SceneSet;
import dev.mce.client.play.SceneHands;
import dev.mce.client.ui.Ui;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * The scenes of blocks of the mechanics arranged with the mouse, right in their open window (D209). Only while the author has
 * switched it on in the look of the mechanics.
 */
final class Arrange {
    private static final List<String> BUTTONS = List.of("take", "bare", "usual", "done");
    private static final int HIGH = 16;
    static boolean on;

    private String held;
    private int button = -1;

    static void listen(IEventBus bus) {
        Arrange a = new Arrange();
        bus.addListener(ScreenEvent.Render.Post.class, e -> a.render(e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
        bus.addListener(ScreenEvent.MouseButtonPressed.Pre.class, e -> {
            if (!here()) return;
            e.setCanceled(true);
            a.press(e.getMouseX(), e.getMouseY(), e.getButton());
        });
        bus.addListener(ScreenEvent.MouseDragged.Pre.class, e -> {
            if (!here()) return;
            e.setCanceled(true);
            a.drag(e.getDragX(), e.getDragY());
        });
        bus.addListener(ScreenEvent.MouseButtonReleased.Pre.class, e -> {
            if (!here()) return;
            e.setCanceled(true);
            if (a.button >= 0) save();
            a.button = -1;
            a.held = null;
        });
        bus.addListener(ScreenEvent.MouseScrolled.Pre.class, e -> {
            if (!here()) return;
            e.setCanceled(true);
            String at = over(e.getMouseX(), e.getMouseY());
            double by = Math.signum(e.getScrollDeltaY());
            if (at == null) SceneHands.nearer(by * 0.25);
            else SceneHands.move(at, 0, 0, by * 0.1);
            save();
        });
    }

    private static boolean here() {
        return on && SceneHands.scene() != null;
    }

    private static String over(double x, double y) {
        for (Map.Entry<String, float[]> e : SceneHands.spots().entrySet())
            if (Math.hypot(e.getValue()[0] - x, e.getValue()[1] - y) < 8) return e.getKey();
        return null;
    }

    private static int wide() {
        return Math.min(110, (Minecraft.getInstance().getWindow().getGuiScaledWidth() - 16) / BUTTONS.size() - 4);
    }

    private void press(double x, double y, int with) {
        int i = (int) ((x - 8) / (wide() + 4));
        if (y >= 22 && y < 22 + HIGH && x >= 8 && i < BUTTONS.size()) {
            does(BUTTONS.get(i));
            return;
        }
        held = over(x, y);
        button = with;
    }

    private void drag(double dx, double dy) {
        if (button < 0) return;
        if (held != null) SceneHands.move(held, dx, dy, 0);
        else if (button == 0) SceneHands.walk(dx, dy);
        else SceneHands.turn(dx, dy);
    }

    private static void does(String what) {
        String scene = SceneHands.scene();
        switch (what) {
            case "take" -> FileWindow.ask("mce.editor.arrange.take", scene, LookTake.PICTURES, l -> {
                String file = LookTake.picture(new LookFiles(), l.get(0), "scene_" + scene.replace('/', '_') + ".png");
                if (file != null) SceneSet.picture(scene, file);
                save();
            }, () -> {});
            case "bare" -> SceneSet.picture(scene, "");
            case "usual" -> SceneSet.usual(scene);
            default -> on = false;
        }
        save();
    }

    private static void save() {
        try {
            SceneSet.save();
        } catch (IOException e) {
            org.slf4j.LoggerFactory.getLogger("MCE/Editor").error("scenes.json", e);
        }
    }

    private void render(GuiGraphics g, int mx, int my) {
        if (!here()) return;
        var font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        String near = held != null ? held : over(mx, my);
        SceneHands.spots().forEach((k, at) -> {
            int x = Math.round(at[0]), y = Math.round(at[1]);
            boolean lit = k.equals(near);
            g.fill(x - 4, y - 4, x + 5, y + 5, 0xC0000000);
            g.fill(x - 3, y - 3, x + 4, y + 4, lit ? Ui.gold() : Ui.text());
            if (lit) Ui.centered(g, font, I18n.get("mce.editor.arrange.spot." + k), x, y - 15, Ui.gold());
        });
        g.fill(0, 0, g.guiWidth(), 42, 0xC0080A12);
        String told = I18n.get("mce.editor.arrange.hint");
        g.drawString(font, Ui.fit(font, told, g.guiWidth() - 16), 8, 7, Ui.text());
        int w = wide();
        for (int i = 0; i < BUTTONS.size(); i++) {
            int x = 8 + i * (w + 4);
            boolean lit = mx >= x && mx < x + w && my >= 22 && my < 22 + HIGH;
            g.fill(x, 22, x + w, 22 + HIGH, lit ? 0xFF3A4468 : 0xFF232A42);
            String words = Ui.fit(font, I18n.get("mce.editor.arrange." + BUTTONS.get(i)), w - 6);
            Ui.centered(g, font, words, x + w / 2f, 26, lit ? Ui.gold() : Ui.text());
        }
        g.pose().popPose();
    }
}
