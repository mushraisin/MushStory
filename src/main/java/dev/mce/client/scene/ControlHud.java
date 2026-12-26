package dev.mce.client.scene;

import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.KeyCard;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Control;
import dev.mce.data.model.TrackKey;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** The hint of a running control (D27): which key does what, how far it is and how much time is left. */
final class ControlHud {
    private static final int HEIGHT = KeyCard.HEIGHT;
    private static final int GAP = 6;
    private static final int BAR = 120;

    private final StoryLocale locale;
    private final SceneControls keys;
    private int base;

    ControlHud(StoryLocale locale, SceneControls keys) {
        this.locale = locale;
        this.keys = keys;
    }

    void render(GuiGraphics g, ScenePlayback s, float partial, int bar) {
        // right over the lower bar, or over the place of subtitles when there is no bar
        base = bar > 0 ? g.guiHeight() - bar - 14 : g.guiHeight() - 112;
        var all = s.timeline.extras().controls();
        if (s.control >= 0) {
            draw(g, s, all.get(s.control), -3, 1f, partial);
        } else if (s.ended >= 0) {
            float out = 1f - Mth.clamp((s.endedAge + partial - 4) / 8f, 0f, 1f);
            draw(g, s, all.get(s.ended), s.result, out, partial);
        } else if (s.instance < 0) {
            keys.preview(s, g);
            // the editor shows the hint over the piece it covers
            double t = s.time(partial);
            for (TrackKey.Control c : all) {
                if (t >= c.t() && t <= c.t() + Math.max(8, c.ticks())) draw(g, s, c, -3, 1f, partial);
            }
        }
    }

    /** @param result -3 while it runs, -1 when missed, or the key that decided it */
    private void draw(GuiGraphics g, ScenePlayback s, TrackKey.Control c, int result, float alpha, float partial) {
        if (alpha <= 0.02f || c.cursor()) return; // AnswerCards show that one
        Font font = Minecraft.getInstance().font;
        List<Control.Input> in = c.inputs();
        int[] wide = new int[in.size()];
        int row = -GAP, widest = 0;
        for (int i = 0; i < wide.length; i++) {
            wide[i] = KeyCard.width(font, key(in.get(i)), words(g, in.get(i)));
            row += wide[i] + GAP;
            widest = Math.max(widest, wide[i]);
        }
        boolean column = row > g.guiWidth() - 40;
        int height = column ? in.size() * (HEIGHT + GAP) - GAP : HEIGHT;
        int cx = g.guiWidth() / 2, y = base - height;
        if (c.text().isPresent()) {
            var rows = Ui.rows(font, locale.text(c.text().get()), g.guiWidth() - 80);
            int at = y - 3 - rows.size() * Ui.ROW;
            for (var line : rows) {
                Ui.centered(g, font, line, g.guiWidth() / 2f, at, Ui.text(Game.bright(), alpha));
                at += Ui.ROW;
            }
        }
        float x = (g.guiWidth() - (column ? widest : row)) / 2f;
        for (int i = 0; i < wide.length; i++) {
            boolean chosen = result == i && c.mode() == Control.Mode.CHOOSE;
            boolean less = result >= 0 && !chosen && c.mode() == Control.Mode.CHOOSE || result == -3 && s.closed(i);
            float a = less || s.vote != null && s.vote.bright(i) < 1 ? alpha * 0.35f : alpha;
            int color = result == -1 ? Game.red() : result >= 0 ? Game.green() : Game.text();
            // a key to press again and again taps by itself until the player joins in
            boolean tap = c.mode() == Control.Mode.MASH && s.age / 4 % 2 == 0 && s.control >= 0;
            g.pose().pushPose();
            g.pose().translate(Math.round(x), column ? y + i * (HEIGHT + GAP) : y, 0);
            Game.slip(g, 0, 0, column ? widest : wide[i], HEIGHT, a);
            KeyCard.content(g, font, key(in.get(i)), words(g, in.get(i)), keys.held(i) || tap, color, a);
            if (s.vote != null && s.control >= 0) s.vote.faces(g, font, i, (column ? widest : wide[i]) - 3, -5, a);
            g.pose().popPose();
            if (!column) x += wide[i] + GAP;
        }
        int at = y + height + 5;
        if (c.mode() != Control.Mode.CHOOSE) {
            Game.bar(g, cx - BAR / 2, cx + BAR / 2, at, s.progress(c, partial), Game.shine(), alpha);
            at += 5;
        }
        if (s.vote != null && s.control >= 0) s.vote.status(g, font, cx - s.vote.width(font) / 2, at + 2, alpha);
        else if (c.time() > 0 && result == -3 && s.left >= 0) {
            float left = Mth.clamp((s.left - partial) / c.time(), 0f, 1f);
            int half = Math.round(BAR / 2f * left);
            g.fill(cx - half, at, cx + half, at + 1, Ui.fade(left < 0.3f ? Game.bad() : Game.bright(), alpha));
        }
    }

    private static KeyMapping key(Control.Input in) {
        return SceneControls.mapping(in.key());
    }

    private String words(GuiGraphics g, Control.Input in) {
        Font font = Minecraft.getInstance().font;
        return KeyCard.fit(font, key(in), in.text().map(locale::text).orElse(""), g.guiWidth() - 40);
    }
}
