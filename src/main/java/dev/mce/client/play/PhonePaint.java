package dev.mce.client.play;

import dev.mce.client.dialogue.Faces;
import dev.mce.client.look.Tint;
import dev.mce.client.play.FarContact.Said;
import dev.mce.client.ui.Ui;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/** What a phone shows, piece by piece (D105, D127). */
final class PhonePaint {

    static final int STATUS = 11;

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    static void text(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font(), s, x, y, color, false);
    }

    /** The way back to the list. */
    static void arrow(GuiGraphics g, int x, int y, int color) {
        for (int i = 0; i < 4; i++) {
            g.fill(x + i, y - i, x + i + 2, y + 1 - i, color);
            g.fill(x + i, y + i, x + i + 2, y + 1 + i, color);
        }
    }

    /** Above everything on the screen: the time, how good the signal is, the battery. */
    static void status(GuiGraphics g, int[] s) {
        int y = s[1] + 2, x = s[2] - 7;
        text(g, clock(), s[0] + 5, y, Tint.PHONE_SOFT.now());
        g.fill(x - 12, y, x, y + 7, Tint.PHONE_SOFT.now());
        g.fill(x - 11, y + 1, x - 1, y + 6, 0xFF0C1430);
        g.fill(x, y + 2, x + 1, y + 5, Tint.PHONE_SOFT.now());
        g.fill(x - 10, y + 2, x - 4, y + 5, 0xFF7CE0A0);
        for (int i = 0; i < 4; i++)
            g.fill(x - 25 + i * 3, y + 5 - i * 2, x - 23 + i * 3, y + 7, i < 3 ? Tint.PHONE_SOFT.now() : 0xFF34466E);
    }

    static void bubble(GuiGraphics g, int x0, int y0, int x1, int y1, int fill, int edge) {
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);
        g.fill(x0 + 2, y0, x1 - 2, y0 + 1, edge);
        g.fill(x0 + 2, y1 - 1, x1 - 2, y1, Ui.mix(edge, fill, 0.35f));
        g.fill(x0, y0 + 2, x0 + 1, y1 - 2, edge);
        g.fill(x1 - 1, y0 + 2, x1, y1 - 2, Ui.mix(edge, fill, 0.35f));
        for (int x : new int[] {x0 + 1, x1 - 2}) {
            g.fill(x, y0 + 1, x + 1, y0 + 2, edge);
            g.fill(x, y1 - 2, x + 1, y1 - 1, Ui.mix(edge, fill, 0.35f));
        }
    }

    static void face(GuiGraphics g, FarContact c, ResourceLocation skin, int x, int y, int size) {
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, Tint.PHONE_THEIR_EDGE.now());
        if (skin != null) {
            Faces.draw(g, skin, x, y, size, 1);
            return;
        }
        g.fill(x, y, x + size, y + size, Tint.PHONE_THEIRS.now());
        String first = c.called().isEmpty() ? "?" : c.called().substring(0, 1);
        text(g, first, x + (size - font().width(first) + 1) / 2, y + (size - Ui.INK) / 2, Tint.PHONE_WORDS.now());
    }

    /** Nobody is chosen: the time of the day, large. */
    static void clock(GuiGraphics g, int cx, float alpha) {
        g.pose().pushPose();
        g.pose().translate(cx, g.guiHeight() * 0.4f, 0);
        g.pose().scale(4, 4, 1);
        g.drawString(font(), clock(), -font().width(clock()) / 2, -4, Ui.fade(0xFFB8D0FF, alpha), false);
        g.pose().popPose();
        String day = I18n.get("mce.play.far.day", Minecraft.getInstance().level.getDayTime() / 24000 + 1);
        text(g, day, cx - font().width(day) / 2, Math.round(g.guiHeight() * 0.4f) + 24, Ui.fade(Tint.PHONE_SOFT.now(), alpha));
    }

    static String clock() {
        long t = (Minecraft.getInstance().level.getDayTime() + 6000) % 24000;
        return String.format(Locale.ROOT, "%d:%02d", t / 1000, t % 1000 * 60 / 1000);
    }

    static String said(Said s) {
        return s.who().equals("missed") ? I18n.get("mce.play.far.missed") : s.text();
    }

    /** What has been said, from the newest upward; @return where the oldest ends above */
    static int talk(GuiGraphics g, int[] s, List<Said> all, boolean typing, int y, int wrap) {
        if (typing) {
            bubble(g, s[0] + 4, y - 15, s[0] + 30, y, Tint.PHONE_THEIRS.now(), Tint.PHONE_THEIR_EDGE.now());
            long t = net.minecraft.Util.getMillis() / 180;
            for (int i = 0; i < 3; i++) {
                int up = t % 5 == i ? 1 : 0;
                g.fill(s[0] + 11 + i * 5, y - 8 - up, s[0] + 13 + i * 5, y - 6 - up, up > 0 ? Tint.PHONE_WORDS.now() : Tint.PHONE_SOFT.now());
            }
            y -= 18;
        }
        for (int i = all.size() - 1; i >= 0; i--) {
            Said m = all.get(i);
            if (m.who().equals("missed")) {
                String words = said(m);
                text(g, words, (s[0] + s[2] - font().width(words)) / 2, y - 10, 0xFFFF8A78);
                y -= 16;
                continue;
            }
            boolean me = m.who().equals("me");
            List<FormattedCharSequence> rows = font().split(Component.literal(m.text()), wrap);
            int w = 0;
            for (var r : rows) w = Math.max(w, font().width(r));
            int h = rows.size() * 10 + 7, x0 = me ? s[2] - 4 - w - 12 : s[0] + 4;
            bubble(g, x0, y - h, x0 + w + 12, y, me ? Tint.PHONE_MINE.now() : Tint.PHONE_THEIRS.now(), me ? Tint.PHONE_MY_EDGE.now() : Tint.PHONE_THEIR_EDGE.now());
            int ty = y - h + 4;
            for (var r : rows) {
                g.drawString(font(), r, x0 + 6, ty, me ? Tint.PHONE_WARM.now() : Tint.PHONE_WORDS.now(), false);
                ty += 10;
            }
            y -= h + 4;
        }
        return y;
    }
}
