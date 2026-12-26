package dev.mce.client.play;

import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** Words that come from nowhere beside the look of the player and fall apart again (D94). */
final class Murmur {
    private static final float LETTER = 1.5f, STAYS = 34, GOES = 26;

    private final RandomSource random = RandomSource.create();
    private String words = "";
    private float x, y;
    private int age;
    private long seed;
    private boolean left;

    void say(String text) {
        words = text;
        age = 0;
        seed = random.nextLong();
        left = !left;
        x = left ? 0.05f + random.nextFloat() * 0.06f : 0.62f + random.nextFloat() * 0.06f;
        y = 0.24f + random.nextFloat() * 0.26f;
    }

    void tick() {
        age++;
        if (age > words.length() * LETTER + STAYS + GOES) words = "";
    }

    void reset() {
        words = "";
    }

    void draw(GuiGraphics g, float partial) {
        if (words.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        float now = age + partial;
        RandomSource r = RandomSource.create(seed);
        List<String> rows = font
                .getSplitter()
                .splitLines(words, (int) (g.guiWidth() * 0.29f), net.minecraft.network.chat.Style.EMPTY)
                .stream()
                .map(net.minecraft.network.chat.FormattedText::getString)
                .toList();
        int said = 0;
        for (int i = 0; i < rows.size(); i++) {
            float at = g.guiWidth() * x + i * 5, top = g.guiHeight() * y + i * 12;
            for (char c : rows.get(i).toCharArray()) {
                float born = said++ * LETTER, end = words.length() * LETTER + STAYS + r.nextFloat() * GOES * 0.6f;
                float phase = r.nextFloat() * 6.3f, side = r.nextFloat() - 0.5f;
                float in = Mth.clamp((now - born) / 7, 0, 1), out = Mth.clamp((now - end) / (GOES * 0.4f), 0, 1);
                String s = String.valueOf(c);
                float a = in * (1 - out);
                if (a > 0.03f && c != ' ') {
                    float dx = Mth.sin(now * 0.11f + phase) * 0.35f + side * out * 9;
                    float dy = Mth.cos(now * 0.07f + said * 0.5f) * 0.7f + (1 - in) * 4 - out * 7;
                    letter(g, font, s, at + dx + 1.5f, top + dy + 1, a * 0.22f);
                    letter(g, font, s, at + dx, top + dy, a * 0.85f);
                }
                at += font.width(s);
            }
        }
    }

    private static void letter(GuiGraphics g, Font font, String s, float x, float y, float alpha) {
        if (alpha < 0.03f) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.drawString(font, s, 0, 0, Ui.text(Tint.MURMUR_WORDS.now(), alpha), false);
        g.pose().popPose();
    }
}
