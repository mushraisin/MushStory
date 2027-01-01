package dev.mce.runtime.npc;

import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;

/** The steps of a character (D229): stairs are walked up; they only jump when a whole block stands before them. */
final class NpcSteps extends MoveControl {
    private int bumps;

    NpcSteps(NpcFrame npc) {
        super(npc);
    }

    @Override
    public void tick() {
        if (operation != Operation.MOVE_TO) {
            bumps = 0;
            super.tick();
            return;
        }
        operation = Operation.WAIT;
        double x = wantedX - mob.getX(), z = wantedZ - mob.getZ(), up = wantedY - mob.getY();
        double flat = x * x + z * z;
        if (flat + up * up < 2.5e-7) {
            mob.setZza(0);
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(z, x)) - 90;
        mob.setYRot(rotlerp(mob.getYRot(), yaw, 90));
        mob.setSpeed((float) (speedModifier * mob.getAttributeValue(Attributes.MOVEMENT_SPEED)));
        bumps = mob.horizontalCollision && mob.onGround() ? bumps + 1 : 0;
        if (up > mob.maxUpStep() && flat < 1.2 && bumps > 1) {
            bumps = 0;
            mob.getJumpControl().jump();
            operation = Operation.JUMPING;
        }
    }
}
