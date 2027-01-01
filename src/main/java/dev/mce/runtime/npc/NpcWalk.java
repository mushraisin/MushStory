package dev.mce.runtime.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * One way of a character from where it stands to a place (D229). It looks near by first, then all around; a block it could not
 * get through is left out of the next way. It never jumps at a wall and is never put there: {@link #blocked()} says that no way
 * leads there now, and whoever sent it decides what then.
 */
final class NpcWalk {
    /** How often it checks that it gets on, and how little is standing still. */
    private static final int CHECK = 15;

    private static final double STILL = 0.3;
    /** A block they could not enter is left out so long. */
    private static final int SHUT = 300;
    /** A door is tried again soon: there is often no other way, and somebody else may only have stood in it. */
    private static final int DOOR = 80;

    private final NpcEntity npc;
    private Vec3 aim, was;
    private int last = -100, checked, stuck, rest, tries, wideRest;
    private boolean reaches;

    NpcWalk(NpcEntity npc) {
        this.npc = npc;
    }

    void begin() {
        aim = was = null;
        stuck = rest = tries = wideRest = 0;
        reaches = true;
        if (npc.getNavigation() instanceof NpcWays w) w.ground().forget();
    }

    /** It has looked everywhere, stands as near as it can and gets no further. */
    boolean blocked() {
        return tries >= 3 && npc.tickCount - last <= 1 && npc.getNavigation().isDone();
    }

    void to(Vec3 target, double speed) {
        if (npc.tickCount - last > 1) begin();
        last = npc.tickCount;
        var nav = npc.getNavigation();
        gone();
        double far = npc.position().distanceTo(target);
        boolean moved = aim == null || aim.distanceToSqr(target) > (far > 12 ? 4 : 0.6);
        if (moved && tries > 0 && aim != null && aim.distanceToSqr(target) > 0.6) tries = 0;
        if (wideRest > 0) wideRest--;
        if (rest > 0) rest--;
        if (!moved && !nav.isDone()) {
            nav.setSpeedModifier(speed);
            return;
        }
        if (rest > 0) return;
        aim = target;
        Path way = find(BlockPos.containing(target));
        reaches = way != null && way.canReach();
        rest = reaches ? 8 : 10 + 10 * Math.min(tries, 4);
        if (way == null) {
            tries++;
            return;
        }
        // a way that does not lead there is only worth it when it brings them nearer
        boolean nearer = reaches || way.getEndNode() != null
                && Vec3.atBottomCenterOf(way.getEndNode().asBlockPos()).distanceTo(target) < far - 1;
        if (nearer) {
            if (reaches) tries = 0;
            nav.moveTo(way, speed);
        } else {
            tries++;
            nav.stop();
        }
    }

    private Path find(BlockPos to) {
        if (!(npc.getNavigation() instanceof NpcWays ways)) return npc.getNavigation().createPath(to, 0);
        Path near = ways.find(to, false);
        if (near != null && near.canReach() || wideRest > 0) return near;
        wideRest = 40;
        Path wide = ways.find(to, true);
        return wide != null ? wide : near;
    }

    /** Whoever does not get on turns the leaf of a door in the way, then leaves the block out and goes round it. */
    private void gone() {
        if (++checked < CHECK) return;
        checked = 0;
        Vec3 now = npc.position();
        boolean still = was != null && now.distanceToSqr(was) < STILL * STILL && !npc.getNavigation().isDone();
        was = now;
        if (!still) {
            stuck = 0;
            return;
        }
        stuck++;
        Path way = npc.getNavigation().getPath();
        if (stuck == 1 && npc.doors.turn()) return;
        if (way != null && npc.getNavigation() instanceof NpcWays w) {
            BlockPos at = way.getNextNodePos();
            boolean door = Passage.is(npc.level().getBlockState(at));
            w.ground().shut(at, npc.level().getGameTime() + (door ? DOOR : SHUT));
        }
        npc.getNavigation().stop();
        rest = 0;
        aim = null;
    }
}
