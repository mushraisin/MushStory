package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/** A sign over somebody who goes to tell the others what the player has done (D281); at the edge when out of view. */
final class FolkNewsView extends PlayView {
    /** Ticks a sign stays without news of it. */
    private static final int STAYS = 45;
    private static final float SOFT = 0.14f;

    private static final class Mark {
        boolean good;
        int left;
        float before, now;
    }

    private final Projection screen;
    private final Map<Integer, Mark> all = new HashMap<>();
    private int age;

    FolkNewsView(PlayTools tools) {
        screen = tools.screen();
    }

    @Override
    void on(JsonObject o) {
        Mark m = all.computeIfAbsent(o.get("entity").getAsInt(), k -> new Mark());
        m.good = o.get("good").getAsBoolean();
        m.left = STAYS;
    }

    @Override
    void off(JsonObject o) {
        Mark m = all.get(o.get("entity").getAsInt());
        if (m != null) m.left = 0;
    }

    @Override
    void reset() {
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        for (Mark m : all.values()) {
            m.before = m.now;
            m.now = Mth.clamp(m.now + (--m.left > 0 && free ? SOFT : -SOFT), 0, 1);
        }
        all.values().removeIf(m -> m.left <= 0 && m.now == 0 && m.before == 0);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (all.isEmpty() || mc.level == null || mc.options.hideGui) return;
        all.forEach((id, m) -> {
            float alpha = Mth.lerp(partial, m.before, m.now);
            if (alpha < 0.05f || !(mc.level.getEntity(id) instanceof NpcEntity npc)) return;
            var spot = screen.of(g, npc.getPosition(partial).add(0, npc.tall() + 0.75, 0));
            float w = g.guiWidth() / 2f, h = g.guiHeight() / 2f, x = spot.x(), y = spot.y() - 12;
            if (spot.behind()) { // what is behind is mirrored
                x = x > 0 ? -w : w;
                y = 0;
            }
            int cx = Math.round(w + Mth.clamp(x, 18 - w, w - 18)), cy = Math.round(h + Mth.clamp(y, 20 - h, h - 76));
            int up = (int) Math.round(Math.sin((age + partial) / 5) * 1.2);
            Sign.TALK.medal(g, cx, cy + up, alpha);
            Dots.ring(g, cx + 0.5f, cy + up + 0.5f, 13, 2, 0, 360, Ui.fade(m.good ? Game.good() : Game.bad(), alpha));
        });
    }
}
