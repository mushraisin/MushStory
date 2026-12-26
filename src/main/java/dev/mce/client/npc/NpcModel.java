package dev.mce.client.npc;

import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.Folds;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Figure;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Build;
import dev.mce.runtime.npc.NpcEntity;
import java.util.function.Function;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/** The player model with MCE animations on top of the usual walking and looking (D23). */
final class NpcModel extends PlayerModel<NpcEntity> {
    private final ClientAnims anims;
    private final ModelPart[] parts = {head, body, rightArm, leftArm, rightLeg, leftLeg};
    private final Vector3f at = new Vector3f(), turn = new Vector3f();

    private final Statues statues;

    private final Function<NpcEntity, Figure> figures;
    private final Function<NpcEntity, Build> grown;

    NpcModel(ModelPart root, boolean slim, ClientAnims anims, Statues statues, Function<NpcEntity, Figure> figures,
            Function<NpcEntity, Build> grown) {
        super(root, slim);
        this.statues = statues;
        this.figures = figures;
        this.grown = grown;
        this.anims = anims;
    }

    @Override
    public void setupAnim(NpcEntity npc, float limb, float limbAmount, float age, float headYaw, float headPitch) {
        // some vanilla poses move only a few parts, the rest would keep what the last one left
        for (ModelPart p : parts) p.resetPose();
        head.visible = hat.visible = anims.headless != npc;
        boolean still = statues.is(npc);
        Build build = grown.apply(npc);
        Folds.form(this, figures.apply(npc), build);
        super.setupAnim(npc, limb, still ? 0 : limbAmount, still ? 0 : age, headYaw, headPitch);
        BodyPose pose = anims.pose(npc, age - npc.tickCount);
        pose.build(build);
        Folds.apply(this, pose);
        if (pose.empty()) return;
        place(pose, Bone.HEAD, head, hat);
        place(pose, Bone.BODY, body, jacket);
        place(pose, Bone.RIGHT_ARM, rightArm, rightSleeve);
        place(pose, Bone.LEFT_ARM, leftArm, leftSleeve);
        place(pose, Bone.RIGHT_LEG, rightLeg, rightPants);
        place(pose, Bone.LEFT_LEG, leftLeg, leftPants);
    }

    private void place(BodyPose pose, Bone bone, ModelPart part, ModelPart overlay) {
        at.set(part.x, part.y, part.z);
        turn.set(part.xRot, part.yRot, part.zRot);
        pose.place(bone, at, turn);
        part.setPos(at.x, at.y, at.z);
        part.setRotation(turn.x, turn.y, turn.z);
        overlay.copyFrom(part);
    }
}
