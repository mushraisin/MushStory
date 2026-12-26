package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Where everybody around has walked in the last minutes (D89). Kept only while the player can see it. */
final class Tracks {
    private static final int KEPT = 20 * 150, MOST = 2000;
    private static final double NEAR = 48;

    private record Print(Feet.Foot foot, int color, long at) {}

    private record Last(Vec3 at, boolean left) {}

    private final ArrayDeque<Print> all = new ArrayDeque<>();
    private final Map<Integer, Last> last = new HashMap<>();
    private ClientLevel level;

    /** The colour somebody is seen in. */
    static int color(Entity e) {
        if (e instanceof Enemy) return 0xFF7A60;
        if (e instanceof NpcEntity) return 0xFFD88A;
        return e instanceof Player ? 0x8FE6FF : 0xC9EBB4;
    }

    void clear() {
        all.clear();
        last.clear();
    }

    void tick(LocalPlayer p) {
        if (level != p.clientLevel) clear();
        level = p.clientLevel;
        long now = level.getGameTime();
        while (!all.isEmpty() && (now - all.peek().at > KEPT || all.size() > MOST)) all.poll();
        if (now % 200 == 0) last.keySet().removeIf(id -> level.getEntity(id) == null);
        for (Entity e : level.entitiesForRendering()) {
            if (e == p || !(e instanceof LivingEntity) || !e.onGround() || e.distanceToSqr(p) > NEAR * NEAR) continue;
            float size = Mth.clamp(e.getBbWidth() / 0.6f, 0.45f, 2.2f);
            Vec3 at = e.position();
            Last was = last.get(e.getId());
            if (was == null) {
                last.put(e.getId(), new Last(at, false));
                continue;
            }
            Vec3 d = at.subtract(was.at);
            double far = Math.hypot(d.x, d.z);
            if (far < Feet.STEP * size) continue;
            last.put(e.getId(), new Last(at, !was.left));
            if (far < 4) // else it was moved, not walked
            all.add(new Print(Feet.step(at, (float) Mth.atan2(-d.x, d.z), was.left, size), color(e), now));
        }
    }

    void draw(VertexConsumer c, PoseStack pose, Vec3 eye, float open) {
        long now = level == null ? 0 : level.getGameTime();
        for (Print p : all) {
            double far = p.foot.at().distanceTo(eye);
            if (far > Feet.FAR) continue;
            float fresh = 1 - (now - p.at) / (float) KEPT;
            Feet.draw(c, pose, p.foot, eye, p.color, open * (0.25f + 0.65f * fresh) * (float) (1 - far / Feet.FAR));
        }
    }
}
