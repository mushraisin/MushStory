package dev.mce.runtime.play;

import dev.mce.data.model.Hunted;
import dev.mce.runtime.npc.NpcEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

/** Where somebody who looks for the player goes while there is nothing to follow (D110). */
final class HuntWays {
    private HuntWays() {}

    /** The next point of the way; without a way somewhere around, now and then nearer to the player. */
    static Vec3 next(HuntRun run, ServerPlayer p, Hunted.Hunt what, NpcEntity npc, int which) {
        List<Vec3> way = run.way(p);
        if (!way.isEmpty()) return way.get(Math.floorMod(which, way.size()));
        boolean nearer = npc.distanceTo(p) > 24 || npc.getRandom().nextInt(3) == 0;
        Vec3 to = nearer ? LandRandomPos.getPosTowards(npc, 14, 5, p.position()) : LandRandomPos.getPos(npc, 12, 5);
        return to == null ? npc.position() : to;
    }

    /** Some way off and not before the eyes of the player. */
    static Vec3 unseen(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        for (int far = 14; far >= 5; far -= 3)
            for (int turn : new int[] {180, 145, -145, 110, -110}) {
                Vec3 at = p.position()
                        .add(Vec3.directionFromRotation(0, p.getYRot() + turn).scale(far));
                for (int y : new int[] {0, 1, -1, 2, -2, 3, -3}) {
                    BlockPos b = BlockPos.containing(at).above(y);
                    if (stands(level, b)) return Vec3.atBottomCenterOf(b);
                }
            }
        return p.position();
    }

    private static boolean stands(ServerLevel level, BlockPos b) {
        return level.getBlockState(b).getCollisionShape(level, b).isEmpty()
                && level.getBlockState(b.above())
                        .getCollisionShape(level, b.above())
                        .isEmpty()
                && !level.getBlockState(b.below())
                        .getCollisionShape(level, b.below())
                        .isEmpty();
    }
}
