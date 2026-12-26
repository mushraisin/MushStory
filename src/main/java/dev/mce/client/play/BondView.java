package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.StarChart;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Stars;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundEvents;

/** Tells that somebody got closer or went away: their constellation gets a star or loses one (D104). */
final class BondView extends PlayView {
    private static final int LONG = 90, TURN = 24, STEP = 3, GRID = (Stars.GRID - 1) * STEP + 1;

    private record News(Stars stars, String called, String step, double was, double much) {}

    private final PlayTools tools;
    private final CampView camp;
    private final Deque<News> all = new ArrayDeque<>();
    private int age;

    BondView(PlayTools tools, CampView camp) {
        this.tools = tools;
        this.camp = camp;
    }

    @Override
    void on(JsonObject o) {
        double much = o.get("much").getAsDouble(), was = o.get("was").getAsDouble();
        String step = tools.text().apply(o.get("step").getAsString());
        camp.bond(o.get("npc").getAsString(), much, step);
        if (camp.on() || much == was) return;
        if (all.isEmpty()) age = 0;
        all.add(new News(
                Stars.parse(o.get("sign").getAsString()),
                tools.text().apply(o.get("called").getAsString()),
                o.get("other").getAsBoolean() ? step : "",
                was,
                much));
    }

    @Override
    void off(JsonObject o) {}

    @Override
    void reset() {
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (all.isEmpty() || !free && age == 0) return; // after the talk
        News n = all.peek();
        age++;
        if (age == TURN) {
            boolean up = n.much > n.was;
            MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, up ? 1.3f : 0.6f, 0.8f);
        }
        if (age < LONG) return;
        all.remove();
        age = 0;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (all.isEmpty() || age == 0) return;
        News n = all.peek();
        float t = age + partial, alpha = Math.min(1, Math.min(t, LONG - t) / 9f);
        var font = Minecraft.getInstance().font;
        String how = I18n.get(n.much > n.was ? "mce.play.bond.closer" : "mce.play.bond.farther");
        if (!n.step.isEmpty()) how += ": " + n.step;
        int w = GRID + 20 + Math.max(Ui.ink(font, n.called), Ui.ink(font, how)) + 14,
                x = (g.guiWidth() - w) / 2,
                y = Game.under(w, 14);
        Game.panel(g, x, y, x + w, y + GRID + 14, alpha);
        boolean turned = age >= TURN;
        int lit = n.stars.lit(turned ? n.much : n.was), old = n.stars.lit(turned ? n.was : n.much);
        float flash = turned ? Math.max(0, 1 - (t - TURN) / 22f) : 0;
        StarChart.draw(g, n.stars, x + 8, y + 7, STEP, lit, old, flash, alpha);
        Game.words(g, font, n.called, x + GRID + 16, y + GRID / 2 - 3, Ui.text(Game.bright(), alpha));
        Game.words(g, font, how, x + GRID + 16, y + GRID / 2 + 8, Ui.text(Game.muted(), alpha));
    }
}
