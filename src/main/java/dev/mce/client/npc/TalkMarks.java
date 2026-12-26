package dev.mce.client.npc;

import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Sign;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** A sign over whoever has something new to say to this player (D179). */
final class TalkMarks {
    private static final int FAR = 32;
    private static final float SOFT = 0.12f;

    /** How well a sign can be seen, 0 to 1; a wall or a talk makes it fade. */
    private record Shown(float before, float now) {}

    private final Projection screen;
    private final ClientNpcs npcs;
    private final Map<Integer, Shown> all = new HashMap<>();

    TalkMarks(Projection screen, ClientNpcs npcs) {
        this.screen = screen;
        this.npcs = npcs;
    }

    void clear() {
        all.clear();
    }

    /** @param quiet somebody talks or a scene plays */
    void tick(boolean quiet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        for (NpcEntity n : mc.level.getEntitiesOfClass(NpcEntity.class, mc.player.getBoundingBox().inflate(FAR)))
            if (!n.sceneActor() && npcs.entry(n).filter(NpcPayloads.Entry::mark).isPresent())
                all.putIfAbsent(n.getId(), new Shown(0, 0));
        all.replaceAll((id, s) -> {
            boolean on = !quiet
                    && mc.level.getEntity(id) instanceof NpcEntity n
                    && npcs.entry(n).filter(NpcPayloads.Entry::mark).isPresent()
                    && n.distanceToSqr(mc.player) < FAR * FAR
                    && !n.isInvisibleTo(mc.player)
                    && mc.player.hasLineOfSight(n);
            return new Shown(s.now, Mth.clamp(s.now + (on ? SOFT : -SOFT), 0, 1));
        });
        all.values().removeIf(s -> s.now == 0 && s.before == 0);
    }

    void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (all.isEmpty() || mc.player == null || mc.options.hideGui || mc.screen != null) return;
        all.forEach((id, s) -> {
            float alpha = Mth.lerp(partial, s.before, s.now);
            if (alpha < 0.05f || !(mc.level.getEntity(id) instanceof NpcEntity npc)) return;
            var spot = screen.of(g, npc.getPosition(partial).add(0, npc.getBbHeight() + 0.3 + npcs.above(npc), 0));
            if (Projection.outside(g, spot) > 0) return;
            // whole dots up and down, slowly, like the arrow of a quest
            int up = (int) Math.round(Math.sin((mc.level.getGameTime() + partial) / 14) * 1.5);
            Sign.TALK.medal(
                    g,
                    Math.round(g.guiWidth() / 2f + spot.x()),
                    Math.round(Math.max(18, g.guiHeight() / 2f + spot.y() - 15)) + up,
                    alpha);
        });
    }
}
