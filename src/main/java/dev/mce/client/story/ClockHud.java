package dev.mce.client.story;

import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.KitPayloads;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Time that runs out, under the task (D67). The server counts; between its words the client goes on by itself. */
public final class ClockHud {
    private static final int WIDTH = 158, HEIGHT = 32, SOON = 200;

    private final StoryLocale locale;
    private KitPayloads.Clocks clocks = new KitPayloads.Clocks(List.of(), false);
    private int since;

    ClockHud(StoryLocale locale) {
        this.locale = locale;
    }

    public void on(KitPayloads.Clocks p) {
        clocks = p;
        since = 0;
    }

    void reset() {
        on(new KitPayloads.Clocks(List.of(), false));
    }

    void tick() {
        if (!clocks.runs() || since >= 20) return;
        since++;
        for (KitPayloads.Clock c : clocks.all()) {
            int left = left(c);
            if (left > 0 && left <= SOON && left % 20 == 0)
                Minecraft.getInstance()
                        .getSoundManager()
                        .play(SimpleSoundInstance.forUI(
                                SoundEvents.NOTE_BLOCK_HAT.value(), left <= 60 ? 1.4f : 1, 0.5f));
        }
    }

    private int left(KitPayloads.Clock c) {
        return Math.max(0, c.left() - since);
    }

    /** Whole seconds, the one that runs counts as well: 1:05. */
    static String said(int ticks) {
        int s = (ticks + 19) / 20;
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    /** @param y where there is room under the task */
    public void render(GuiGraphics g, int y) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;
        Font font = mc.font;
        for (KitPayloads.Clock c : clocks.all()) {
            int left = left(c), x1 = g.guiWidth() - 4, x0 = x1 - WIDTH;
            boolean soon = left <= SOON;
            int color = soon ? Game.red() : Game.gold();
            Game.slip(g, x0, y, x1, y + HEIGHT, 1);
            Sign.CLOCK.draw(g, x0 + 9, y + 8, 1);
            String time = said(left);
            int w = font.width(time);
            // the last seconds beat
            float beat = soon && clocks.runs() ? 1 - left % 20 / 20f : 0;
            Game.words(g, font, time, x1 - 9 - w, y + 9, Ui.mix(Game.text(), color, soon ? 1 - beat * 0.5f : 0));
            String text = c.text().map(locale::text).orElse(I18n.get("mce.timer.left"));
            Game.words(g, font, Ui.fit(font, text, WIDTH - 40 - w), x0 + 22, y + 9, Game.text());
            Game.bar(g, x0 + 9, x1 - 9, y + 21, left / (float) c.ticks(), color, 1);
            y += HEIGHT + 4;
        }
    }
}
