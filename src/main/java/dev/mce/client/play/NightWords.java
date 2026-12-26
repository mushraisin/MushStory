package dev.mce.client.play;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** The name of the one the moth is at and what the keys do, while a hero is chosen (D91). */
final class NightWords {
    private static final int APART = 14;
    private String name = "", about = "";
    private float seen;
    private long last;

    /**
     * @param shown how much of it is seen, 0 to 1
     * @param chooses the player chooses here; else the story does
     * @param left seconds until the offer is gone, below zero when it stays
     */
    void render(
            GuiGraphics g,
            String who,
            String what,
            float shown,
            boolean chooses,
            boolean must,
            boolean several,
            double left) {
        long at = System.nanoTime();
        float dt = Math.min(0.1f, (at - last) / 1e9f);
        last = at;
        // one name goes before the next one comes
        boolean same = who.equals(name);
        seen = Math.clamp(seen + (same ? dt * 4 : -dt * 7), 0, 1);
        if (seen == 0 && !same) {
            name = who;
            about = what;
        }
        float a = shown * seen;
        Font font = Minecraft.getInstance().font;
        int cx = g.guiWidth() / 2, y = g.guiHeight() - 84;
        if (a > 0.02f) {
            int w = Ui.ink(font, name) + 22;
            Game.plate(g, font, name, cx - w / 2, y, Game.bright(), a);
            if (!about.isEmpty()) Ui.centered(g, font, about, cx, y + 20, Ui.text(Game.calm(), a));
        }
        if (!chooses || shown <= 0.02f) return;
        keys(g, font, cx, g.guiHeight() - 34, shown, must, several);
        if (left >= 0)
            Game.bar(g, cx - 40, y + 34, cx + 40, y + 38, (float) Math.min(1, left / 10), Game.shine(), shown);
    }

    private record Part(List<KeyMapping> keys, String words) {}

    private static void keys(GuiGraphics g, Font font, int cx, int y, float a, boolean must, boolean several) {
        var o = Minecraft.getInstance().options;
        List<Part> all = new ArrayList<>();
        if (several) all.add(new Part(List.of(o.keyLeft, o.keyRight), I18n.get("mce.play.heroes.other")));
        all.add(new Part(List.of(o.keyAttack), I18n.get("mce.play.heroes.take")));
        String back = must ? "" : I18n.get("mce.play.heroes.back");
        int w = -APART;
        for (Part p : all) {
            for (KeyMapping k : p.keys) w += Keys.width(font, k) + 3;
            w += 3 + Ui.ink(font, p.words) + APART;
        }
        if (!must) w += Game.chip(g, font, "Esc", 0, -100, 0) + 6 + Ui.ink(font, back) + APART;
        int x = cx - w / 2;
        Game.slip(g, x - 10, y - 8, x + w + 10, y + 15, a);
        for (Part p : all) {
            for (KeyMapping k : p.keys) x += Keys.draw(g, font, k, x, y, a) + 3;
            x += 3;
            Game.words(g, font, p.words, x, y, Ui.text(Game.text(), a));
            x += Ui.ink(font, p.words) + APART;
        }
        if (must) return;
        x += Game.chip(g, font, "Esc", x, y, a) + 6;
        Game.words(g, font, back, x, y, Ui.text(Game.text(), a));
    }

    /** Whom the cursor is on, or -1. */
    int over(Projection screen, Night night, double x, double y) {
        var window = Minecraft.getInstance().getWindow();
        int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight(), found = -1;
        double near = Double.MAX_VALUE;
        for (int i = 0; i < night.all.size(); i++) {
            var body = night.all.get(i).figure.body;
            var low = screen.of(w, h, body.position());
            var top = screen.of(w, h, body.position().add(0, body.getBbHeight(), 0));
            if (low.behind() || top.behind()) continue;
            double fromX = x - w / 2.0, fromY = y - h / 2.0; // places are told from the middle of the screen
            double tall = low.y() - top.y(), off = Math.abs(fromX - (low.x() + top.x()) / 2);
            if (off > tall * 0.45 || fromY < top.y() - 8 || fromY > low.y() + 8 || off / tall > near) continue;
            near = off / tall;
            found = i;
        }
        return found;
    }
}
