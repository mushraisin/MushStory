package dev.mce.runtime.npc;

import dev.mce.data.model.NpcDef;
import java.util.Optional;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A character that flies (D74): its ways lead through the air, and between them it hangs over its place. */
final class NpcFlight {
    private static final double FASTEST = 0.16;

    private final NpcEntity npc;
    private double height, sway;
    private boolean on;

    NpcFlight(NpcEntity npc) {
        this.npc = npc;
    }

    void tick(Optional<NpcDef.Flight> now) {
        if (now.isPresent() != on) {
            on = now.isPresent();
            npc.wings(on);
        }
        height = now.map(NpcDef.Flight::height).orElse(0.0);
        sway = now.map(NpcDef.Flight::sway).orElse(0.0);
        if (on && npc.getNavigation().isDone()) hang();
    }

    /** Where it is when it is at this place of the story. */
    Vec3 over(Vec3 place) {
        return on ? place.add(0, height, 0) : place;
    }

    /** The place of the story it is at now. */
    Vec3 place() {
        return on ? npc.position().subtract(0, height, 0) : npc.position();
    }

    private void hang() {
        double t = (npc.tickCount + npc.getId() * 37) * 0.045;
        Vec3 to =
                over(npc.home()).add(Math.sin(t) * sway, Math.sin(t * 1.7 + 1) * sway * 0.6, Math.cos(t * 0.8) * sway);
        Vec3 way = to.subtract(npc.position()).scale(0.09);
        if (way.length() > FASTEST) way = way.normalize().scale(FASTEST);
        npc.setDeltaMovement(npc.getDeltaMovement().lerp(way, 0.25));
        npc.setYRot(Mth.approachDegrees(npc.getYRot(), npc.getYHeadRot(), 5));
        npc.setYBodyRot(npc.getYRot());
    }
}
