package dev.mce.client.story;

import dev.mce.client.play.BossBar;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Enums.BossLook;
import dev.mce.runtime.net.FightPayloads;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** The health of the one the player fights with, at the top (D79): a thing that breaks (D160), or a plain line. */
public final class FightHud {
    private static final int HALF = 112, HIGH = Game.LIQUID, TOP = 29;

    private final StoryLocale locale;
    private final BossBar thing = new BossBar();
    private FightPayloads.Bar bar;
    /** What is drawn runs after what is true; {@code trail} shows how much the last hits took. */
    private float shown, was, trail, trailWas, in, inWas, hit;

    public FightHud(StoryLocale locale) {
        this.locale = locale;
    }

    public void on(FightPayloads.Bar b) {
        if (bar == null || !bar.on() && b.on()) {
            shown = was = trail = trailWas = 0; // it fills up at first
            thing.begin(b.look());
        } else if (b.part() < bar.part()) {
            hit = 1;
            thing.hit(bar.part(), b.part(), bar.marks());
        }
        if (!b.on() && bar != null)
            b = new FightPayloads.Bar(b.entity(), bar.name(), b.part(), bar.marks(), false, false, bar.look());
        bar = b;
    }

    public void reset() {
        bar = null;
        in = inWas = 0;
    }

    public void tick() {
        if (bar == null || Minecraft.getInstance().isPaused()) return;
        was = shown;
        trailWas = trail;
        inWas = in;
        boolean fills = bar.part() > shown;
        shown += fills ? Math.min(0.03f, bar.part() - shown) : (bar.part() - shown) * 0.6f;
        trail = Math.max(shown, trail - 0.008f);
        in = Mth.clamp(in + (bar.on() ? 0.08f : -0.04f), 0, 1);
        hit *= 0.75f;
        thing.tick(shown, bar.on());
        if (!bar.on() && in == 0) bar = null;
    }

    /** So much of the upper edge is taken now; news comes under it. */
    public int low() {
        return bar == null || bar.look() == BossLook.LINE ? Math.round(in * 30) : Math.round(in * BossBar.low(bar.look()));
    }

    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (bar == null || mc.options.hideGui) return;
        float partial = delta.getGameTimeDeltaPartialTick(false), alpha = Ui.settle(Mth.lerp(partial, inWas, in));
        if (alpha < 0.03f) return;
        Font font = mc.font;
        String name = bar.name().map(locale::text).orElse("");
        if (bar.look() != BossLook.LINE) {
            float part = Mth.lerp(partial, was, shown);
            thing.draw(g, font, name, part, bar.marks(), alpha, bar.on(), bar.open(), hit, partial);
            return;
        }
        int cx = g.guiWidth() / 2, half = Math.min(HALF, g.guiWidth() / 2 - 20), y = TOP;
        int x0 = cx - half, x1 = cx + half;
        g.pose().pushPose();
        g.pose().translate(0, (alpha - 1) * 14, 0);
        Game.plate(g, font, name, cx - (Ui.ink(font, name) + 22) / 2, y - 22, 0xFFFFFFFF, alpha);
        Game.part(g, "bar", x0 - 2, y - 2, x1 + 2, y + HIGH + 2, alpha);
        int w = x1 - x0;
        int late = x0 + Math.round(w * Mth.lerp(partial, trailWas, trail));
        int now = x0 + Math.round(w * Mth.lerp(partial, was, shown));
        g.fill(now, y, late, y + HIGH, Ui.fade(0xFFFFF2D0, alpha * 0.9f));
        Game.liquid(g, x0, now, y, Ui.mix(FightMarks.RED, 0xFFFFFFFF, hit * 0.7f), alpha);
        for (float m : bar.marks()) {
            int x = x0 + Math.round(w * m);
            g.fill(x, y, x + 1, y + HIGH, Ui.fade(0xFF2A0A18, alpha));
            g.fill(x + 1, y, x + 2, y + HIGH, Ui.fade(0xFFFFE2A0, alpha * (bar.part() > m ? 1 : 0.4f)));
        }
        if (bar.open()) // it can be hurt more now
        Ui.frame(g, x0 - 3, y - 3, x1 + 3, y + HIGH + 3, Ui.fade(0xFFFFE08A, alpha));
        Game.part(g, "bar_ends", x0 - 2, y - 2, x1 + 2, y + HIGH + 2, alpha);
        g.pose().popPose();
    }
}
