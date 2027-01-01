package dev.mce.client.selftest;

import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.client.ClientHooks;

/** Clicks and drags of a script, the same way real ones go. */
final class Pointer {
    private Pointer() {}

    static void press(Screen s, double x, double y, int button) {
        if (!ClientHooks.onScreenMouseClickedPre(s, x, y, button)) s.mouseClicked(x, y, button);
    }

    /** From x y, to x y; "right" before them for the right button. */
    /** "@knife" is the place of the thing called so, which the window tells as " knife@120,80". */
    static String named(String arg, String state) {
        return Pattern.compile("@(\\w+)").matcher(arg).replaceAll(m -> {
            var at = Pattern.compile(" " + m.group(1) + "@(-?\\d+),(-?\\d+)").matcher(state);
            return at.find() ? at.group(1) + " " + at.group(2) : "0 0";
        });
    }

    /** A key held in a window until "lift", and a click of the right button. */
    static void more(Screen s, String op, String arg) {
        if (s == null) return;
        if (op.equals("right")) {
            String[] v = arg.split(" ");
            press(s, Double.parseDouble(v[0]), Double.parseDouble(v[1]), 1);
            s.mouseReleased(Double.parseDouble(v[0]), Double.parseDouble(v[1]), 1);
            return;
        }
        int code = com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard." + arg).getValue();
        if (op.equals("fly")) s.keyPressed(code, 0, 0);
        else s.keyReleased(code, 0, 0);
    }

    static void drag(Minecraft mc, String arg) {
        int button = arg.startsWith("right ") ? 1 : 0;
        String[] v = arg.substring(button * 6).split(" ");
        double x = Double.parseDouble(v[0]), y = Double.parseDouble(v[1]);
        double tx = Double.parseDouble(v[2]), ty = Double.parseDouble(v[3]);
        if (mc.screen != null) press(mc.screen, x, y, button);
        for (int i = 1; i <= 4 && mc.screen != null; i++) {
            dragged(mc.screen, x + (tx - x) * i / 4, y + (ty - y) * i / 4, button, (tx - x) / 4, (ty - y) / 4);
        }
        if (mc.screen != null) released(mc.screen, tx, ty, button);
    }

    private static double[] haul;
    private static int hauled;

    /** Takes hold and goes to another point step by step, as a hand does; the button stays down. */
    static void haul(Screen s, String arg) {
        haul = java.util.Arrays.stream(arg.split(" ")).mapToDouble(Double::parseDouble).toArray();
        hauled = 0;
        if (s != null) press(s, haul[0], haul[1], 0);
    }

    static boolean hauling() {
        return haul != null;
    }

    static boolean hauls(Screen s) {
        if (haul == null) return false;
        double all = haul[4], dx = (haul[2] - haul[0]) / all, dy = (haul[3] - haul[1]) / all;
        hauled++;
        if (s != null) dragged(s, haul[0] + dx * hauled, haul[1] + dy * hauled, 0, dx, dy);
        if (hauled >= all) haul = null;
        return true;
    }

    /** With what listens before the window does. */
    private static void dragged(Screen s, double x, double y, int button, double dx, double dy) {
        if (!ClientHooks.onScreenMouseDragPre(s, x, y, button, dx, dy)) s.mouseDragged(x, y, button, dx, dy);
    }

    private static void released(Screen s, double x, double y, int button) {
        if (!ClientHooks.onScreenMouseReleasedPre(s, x, y, button)) s.mouseReleased(x, y, button);
    }

    /** A line drawn through many points: x y x y ... */
    static void draw(Minecraft mc, String arg) {
        double[] v = java.util.Arrays.stream(arg.split(" "))
                .mapToDouble(Double::parseDouble)
                .toArray();
        if (mc.screen == null) return;
        press(mc.screen, v[0], v[1], 0);
        for (int i = 2; i + 1 < v.length; i += 2)
            for (int k = 1; k <= 20; k++) {
                double t = k / 20.0, x = v[i - 2] + (v[i] - v[i - 2]) * t, y = v[i - 1] + (v[i + 1] - v[i - 1]) * t;
                mc.screen.mouseDragged(x, y, 0, 0, 0);
            }
        mc.screen.mouseReleased(v[v.length - 2], v[v.length - 1], 0);
    }

    /** The same, after a list has been turned to it. */
    static boolean found(Screen s, String key) {
        boolean still = s.getClass().getSimpleName().matches("(Timeline|Studio)Screen"); // the wheel moves the camera there
        for (int i = 0; i < 80 && !still; i++) {
            Integer y = null;
            for (var c : s.children())
                if (c instanceof AbstractWidget w
                        && w.getMessage().getContents() instanceof TranslatableContents t
                        && t.getKey().equals(key)) y = w.getY() + w.getHeight() / 2;
            if (y == null || y > 20 && y < s.height - 8) break;
            s.mouseScrolled(s.width * 0.6, s.height * 0.5, 0, y < 21 ? 1 : -1);
        }
        return button(s, key);
    }

    /** A page of the list at the side of the editors, which is no button. */
    static boolean page(String key) {
        String page = key.startsWith("mce.editor.home.") ? key.substring(16) : key.startsWith("mce.editor.side.") ? key.substring(16) : "";
        return !page.isEmpty()
                && net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new dev.mce.client.SideEvent(page.equals("back") ? "learn" : page)).isCanceled();
    }

    /** A button by its translation key, wherever it stands; false when there is none. */
    static boolean button(Screen s, String key) {
        for (var c : s.children())
            if (c instanceof AbstractWidget w
                    && w.getMessage().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) {
                press(s, w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0, 0);
                return true;
            }
        var drawn = s instanceof Told t ? t.told(net.minecraft.client.resources.language.I18n.get(key)) : java.util.Optional.<net.minecraft.client.gui.navigation.ScreenRectangle>empty();
        drawn.ifPresent(r -> {
            double x = r.left() + r.width() / 2.0, y = r.top() + r.height() / 2.0;
            press(s, x, y, 0);
            if (Minecraft.getInstance().screen == s) released(s, x, y, 0);
        });
        return drawn.isPresent();
    }
}
