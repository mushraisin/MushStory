package dev.mce.client.npc;

import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Who notices this player (D31, D34). Over a watcher in view: an eye in a ring that fills up, then a red
 * "!". For one out of view: a short bow around the crosshair on the side where they are, filling the
 * same way. Never both for the same watcher.
 */
final class NoticeMarks {
    private static final int POP = 6;
    private static final int DARK = 0xFF10131E;

    private static final class Mark {
        int level;
        float shown;
        float before;
        int age;
        float above; // where the name or the bubble over the head ends
        boolean hidden; // behind a wall
    }

    private final Projection screen;
    private final Map<Integer, Mark> marks = new HashMap<>();

    NoticeMarks(Projection screen) {
        this.screen = screen;
    }

    void on(NpcPayloads.Notice p) {
        Mark m = marks.computeIfAbsent(p.entityId(), k -> new Mark());
        if (p.level() == NpcPayloads.Notice.SPOTTED && m.level != p.level()) m.age = 0;
        m.level = p.level();
    }

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        marks.forEach((id, m) -> {
            m.before = m.shown;
            m.age++;
            float to = Math.min(1, m.level / 20f);
            m.shown += (to - m.shown) * 0.35f;
            if (Math.abs(to - m.shown) < 0.01f) m.shown = to;
            var npc = mc.level == null ? null : mc.level.getEntity(id);
            m.hidden = npc != null && mc.player != null && !mc.player.hasLineOfSight(npc);
        });
        marks.values().removeIf(m -> m.level == 0 && m.shown == 0);
    }

    void clear() {
        marks.clear();
    }

    /** The name and the bubble take this much place over the head now. */
    void above(NpcEntity npc, float above) {
        Mark m = marks.get(npc.getId());
        if (m != null) m.above = above;
    }

    void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (marks.isEmpty() || mc.player == null || mc.options.hideGui) return;
        marks.forEach((id, m) -> {
            if (!(mc.level.getEntity(id) instanceof NpcEntity npc)) return;
            float full = Mth.lerp(partial, m.before, m.shown), alpha = Math.min(1, full * 6);
            if (alpha < 0.05f) return;
            boolean sure = m.level == NpcPayloads.Notice.SPOTTED;
            var feet = npc.getPosition(partial);
            var spot = screen.of(g, feet.add(0, npc.getBbHeight() + 0.3 + m.above, 0));
            float out = Projection.outside(g, spot);
            if (out < 1) sign(g, mc, npc, m, spot, sure, full, alpha * (1 - out) * (m.hidden ? 0.45f : 1), partial);
            if (out > 0) {
                var to = feet.subtract(mc.player.getPosition(partial));
                float turn = (float) Math.toDegrees(Math.atan2(-to.x, to.z)) - mc.player.getViewYRot(partial);
                bow(g, turn, sure, full, alpha * out);
            }
        });
    }

    private void sign(
            GuiGraphics g,
            Minecraft mc,
            NpcEntity npc,
            Mark m,
            Projection.Spot spot,
            boolean sure,
            float full,
            float alpha,
            float partial) {
        // it jumps when one is seen; whole dots, so it does not get larger
        int up = sure ? Math.round(6 * Math.max(0, 1 - (m.age + partial) / POP)) : 0;
        int cx = Math.round(g.guiWidth() / 2f + spot.x());
        // over the head, but never over the upper edge when one stands close
        int cy = Math.round(Math.max(18, g.guiHeight() / 2f + spot.y() - 16)) - up;
        (sure ? Sign.ALERT : Sign.EYE).medal(g, cx, cy, alpha);
        Dots.ring(g, cx + 0.5f, cy + 0.5f, 13, 4, 0, 360, Ui.fade(DARK, alpha * 0.75f));
        int color = Ui.fade(sure ? Game.bad() : Game.shine(), alpha);
        Dots.ring(g, cx + 0.5f, cy + 0.5f, 13, 2, 0, sure ? 360 : 360 * full, color);
    }

    /** It keeps its length and fills from the middle to both ends. */
    private static void bow(GuiGraphics g, float turn, boolean sure, float full, float alpha) {
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f, half = 22, part = sure ? half : half * full;
        Dots.ring(g, cx, cy, 46, 5, turn - half - 1, turn + half + 1, Ui.fade(DARK, alpha * 0.7f));
        Dots.ring(g, cx, cy, 46, 3, turn - part, turn + part, Ui.fade(sure ? Game.bad() : Game.shine(), alpha));
    }
}
