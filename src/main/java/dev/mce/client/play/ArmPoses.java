package dev.mce.client.play;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

/** How arms are held with things of the mod; named in META-INF/enumextensions.json. */
public final class ArmPoses {
    /** The arm is stretched to where the player looks (D111). */
    public static final EnumProxy<HumanoidModel.ArmPose> POINTS =
            new EnumProxy<>(HumanoidModel.ArmPose.class, false, (IArmPoseTransformer) (model, who, arm) -> {
                boolean right = arm == HumanoidArm.RIGHT;
                var part = right ? model.rightArm : model.leftArm;
                part.xRot = model.head.xRot - 1.35f;
                part.yRot = model.head.yRot + (right ? -0.12f : 0.12f);
                part.zRot = 0;
            });

    /** A thing is held before the eyes (D115). */
    public static final EnumProxy<HumanoidModel.ArmPose> LOOKS =
            new EnumProxy<>(HumanoidModel.ArmPose.class, false, (IArmPoseTransformer) (model, who, arm) -> {
                boolean right = arm == HumanoidArm.RIGHT;
                var part = right ? model.rightArm : model.leftArm;
                part.xRot = model.head.xRot - 1.75f;
                part.yRot = model.head.yRot + (right ? -0.42f : 0.42f);
                part.zRot = 0;
            });

    private ArmPoses() {}
}
