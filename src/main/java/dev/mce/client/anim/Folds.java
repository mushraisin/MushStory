package dev.mce.client.anim;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.runtime.anim.BodyPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

/** Bends the elbows, knees and spine of a whole model: a skin with its outer layer, or armour (D24). */
public final class Folds {
    private Folds() {}

    /** Takes the bends from a pose; an empty pose straightens everything. */
    public static void apply(HumanoidModel<?> m, BodyPose pose) {
        fold(pose, Bone.CHEST, m.body);
        fold(pose, Bone.RIGHT_FOREARM, m.rightArm);
        fold(pose, Bone.LEFT_FOREARM, m.leftArm);
        fold(pose, Bone.RIGHT_SHIN, m.rightLeg);
        fold(pose, Bone.LEFT_SHIN, m.leftLeg);
        if (!(m instanceof PlayerModel<?> p)) return;
        fold(pose, Bone.CHEST, p.jacket);
        fold(pose, Bone.RIGHT_FOREARM, p.rightSleeve);
        fold(pose, Bone.LEFT_FOREARM, p.leftSleeve);
        fold(pose, Bone.RIGHT_SHIN, p.rightPants);
        fold(pose, Bone.LEFT_SHIN, p.leftPants);
    }

    private static void fold(BodyPose pose, Bone bone, ModelPart part) {
        ((Fold.Holder) (Object) part).mce$fold(pose.bend(bone), bone == Bone.CHEST);
    }
}
