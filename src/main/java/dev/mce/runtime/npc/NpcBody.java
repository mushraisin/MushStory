package dev.mce.runtime.npc;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.BodyRotationControl;

/** How a body turns: after the head, as the game does it, or as a talk wants it (D147). Runs on both sides. */
final class NpcBody extends BodyRotationControl {
    /** Nobody says how the body stands. */
    static final float FREE = 1000;
    /** Degrees a tick. */
    private static final float FAST = 13, FIRST = 1.5f;
    /** The same while it walks. */
    private static final float WALKS = 18, SWINGS = 4;

    /** So far the head can turn away. */
    private static final float NECK = 72;
    /** Ticks somebody looks aside before the body follows. */
    private static final int LOOKS = 24;
    /** Ticks without a step until somebody stands. */
    private static final int HALT = 4, KNOWS = 5;

    private final NpcFrame npc;
    private float speed;
    private int looked, going, gone;
    private boolean after;

    NpcBody(NpcFrame npc) {
        super(npc);
        this.npc = npc;
    }

    @Override
    public void clientTick() {
        float want = npc.bodyTurn();
        double x = npc.getX() - npc.xo, z = npc.getZ() - npc.zo;
        // a step may be missing between two others: that is no halt yet
        going = x * x + z * z > 2.5e-6 ? HALT : Math.max(0, going - 1);
        gone = going > 0 ? gone + 1 : 0;
        if (going > 0) {
            // the way they are about to go arrives some ticks late; until then it is still the old one
            if (gone < KNOWS) return;
            // who walks turns into the way within some steps and not at once: a path has corners, a body has weight
            float left = Mth.wrapDegrees(npc.getYRot() - npc.yBodyRot);
            speed = Mth.clamp(Math.min(speed + SWINGS, 1 + Math.abs(left) * 0.28f), 0, WALKS);
            npc.yBodyRot += Mth.clamp(left, -speed, speed);
            npc.yHeadRot = Mth.rotateIfNecessary(npc.yHeadRot, npc.yBodyRot, NECK);
            return;
        }
        if (want == FREE) {
            // after the head: when it is turned far, or has looked there for a while
            float off = Math.abs(Mth.wrapDegrees(npc.yHeadRot - npc.yBodyRot));
            looked = off > 12 ? looked + 1 : 0;
            if (off > NECK - 14 || looked > LOOKS) after = true;
            else if (off < 5) after = false;
            if (!after) {
                speed = 0;
                npc.yHeadRot = Mth.rotateIfNecessary(npc.yHeadRot, npc.yBodyRot, NECK);
                return;
            }
            want = npc.yHeadRot;
        }
        float left = Mth.wrapDegrees(want - npc.yBodyRot);
        // it begins slowly and ends slowly
        speed = Math.min(Math.min(FAST, speed + FIRST), 0.6f + Math.abs(left) * 0.24f);
        npc.yBodyRot += Mth.clamp(left, -speed, speed);
        npc.yHeadRot = Mth.rotateIfNecessary(npc.yHeadRot, npc.yBodyRot, NECK);
    }
}
