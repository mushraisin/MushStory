package dev.mce.client.anim;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Figure;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Build;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/** Bends the elbows, knees and spine of a whole model: a skin with its outer layer, or armour (D24). */
public final class Folds {
    private Folds() {}

    /** The form of a skin or of armour (D217, D218); has to come before the bends and before the model is posed. */
    public static void form(HumanoidModel<?> m, Figure figure, Build b) {
        Fold.Form body = new Fold.Form(figure, b.wide(), b.body(), true);
        Fold.Form arm = new Fold.Form(Figure.USUAL, b.wide(), b.body(), false);
        Fold.Form leg = new Fold.Form(Figure.USUAL, b.wide(), b.legs(), false);
        form(body, m.body);
        form(arm, m.rightArm, m.leftArm);
        form(leg, m.rightLeg, m.leftLeg);
        if (!(m instanceof PlayerModel<?> p)) return;
        ((Formed) p).mce$build(b);
        form(body, p.jacket);
        form(arm, p.rightSleeve, p.leftSleeve);
        form(leg, p.rightPants, p.leftPants);
    }

    private static void form(Fold.Form form, ModelPart... parts) {
        for (ModelPart part : parts) ((Fold.Holder) (Object) part).mce$form(form);
    }

    /** What our mixin adds to the model of a player. */
    public interface Formed {
        void mce$build(Build build);
    }

    /** Puts the joints where this build has them, before a pose moves them. */
    public static void stand(PlayerModel<?> m, Build b) {
        m.rightLeg.x = -LEG;
        m.leftLeg.x = LEG;
        stand(b, Bone.HEAD, m.head, m.hat);
        stand(b, Bone.BODY, m.body, m.jacket);
        stand(b, Bone.RIGHT_ARM, m.rightArm, m.rightSleeve);
        stand(b, Bone.LEFT_ARM, m.leftArm, m.leftSleeve);
        stand(b, Bone.RIGHT_LEG, m.rightLeg, m.rightPants);
        stand(b, Bone.LEFT_LEG, m.leftLeg, m.leftPants);
    }

    private static final float LEG = 1.9f;

    private static void stand(Build b, Bone bone, ModelPart part, ModelPart outer) {
        Vector3f at = b.rest(bone, new Vector3f(part.x, part.y, part.z));
        part.setPos(at.x, at.y, at.z);
        if (bone == Bone.HEAD) part.xScale = part.yScale = part.zScale = b.head();
        outer.copyFrom(part);
    }

    /** The arms of a woman hang from narrower shoulders, lower and closer to the body. */
    public static void arms(PlayerModel<?> m) {
        if (((Fold.Holder) (Object) m.body).mce$form().figure() == Figure.USUAL) return;
        arm(m.rightArm, m.rightSleeve, 1);
        arm(m.leftArm, m.leftSleeve, -1);
    }

    private static void arm(ModelPart arm, ModelPart sleeve, int side) {
        arm.x += side * Contour.SHOULDERS;
        arm.y += Contour.LOWER;
        arm.zRot -= side * 0.02f;
        sleeve.copyFrom(arm);
    }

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
