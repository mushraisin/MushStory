package dev.mce.client.dialogue;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** What was said just before, above the line that is said now: with several people one sees who answered whom (D148). */
final class LastLines {
    private static final int MOST = 2, LASTS = 130, LEAVES = 30, ROW = 11;

    private static final class One {
        final String name, text;
        final int color;
        int age;

        One(String name, int color, String text) {
            this.name = name;
            this.color = color;
            this.text = text;
        }
    }

    private final List<One> all = new ArrayList<>();
    /** How far the older ones still have to rise after a new one has come, which gets bright meanwhile. */
    private float rise;

    void add(String name, int color, String text) {
        all.add(new One(name, color, text));
        if (all.size() > MOST) all.remove(0);
        rise = 1;
    }

    void clear() {
        all.clear();
    }

    void tick() {
        rise = Math.max(0, rise - 0.2f);
        all.forEach(o -> o.age++);
        all.removeIf(o -> o.age > LASTS + LEAVES);
    }

    /** @param bottom where the lowest of them ends */
    void render(GuiGraphics g, Font font, int middle, int bottom, int width, float alpha) {
        for (int i = all.size() - 1, up = 1; i >= 0; i--, up++) {
            One o = all.get(i);
            float a = alpha * Mth.clamp((LASTS + LEAVES - o.age) / (float) LEAVES, 0, 1) * (up == 1 ? 0.75f * Math.max(0, 1 - 2 * rise) : 0.45f);
            if (a < 0.05f) continue;
            String name = o.name.isEmpty() ? "" : o.name + ": ";
            String text = Ui.fit(font, o.text, width - font.width(name));
            int w = font.width(name) + font.width(text), x = middle - w / 2;
            float y = bottom - up * ROW + (up == 1 ? 0 : rise * rise * ROW);
            g.pose().pushPose();
            g.pose().translate(0, y, 0);
            g.fill(x - 4, -2, x + w + 4, ROW - 2, Ui.text(0xFF05070C, a * 0.45f));
            g.drawString(font, name, x, 0, Ui.text(Ui.solid(o.color), a));
            g.drawString(font, text, x + font.width(name), 0, Ui.text(Game.bright(), a));
            g.pose().popPose();
        }
    }
}
