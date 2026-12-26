package dev.mce.compat;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.runtime.anim.BodyPose;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.player.AbstractClientPlayer;
import org.joml.Vector3f;

/**
 * Shows MCE body animations on real players through PlayerAnimator (D5, D23): it already changes
 * the player model, its armour, held items and the arms in first person, MCE only supplies bones.
 */
public final class PlayerAnimatorBridge {
    private static final int PRIORITY = 2000;
    private static final Map<String, Bone> PARTS = Map.of(
            "head", Bone.HEAD,
            "torso", Bone.BODY,
            "rightArm", Bone.RIGHT_ARM,
            "leftArm", Bone.LEFT_ARM,
            "rightLeg", Bone.RIGHT_LEG,
            "leftLeg", Bone.LEFT_LEG);

    /** Bones of a player at a partial tick. */
    @FunctionalInterface
    public interface Source {
        BodyPose pose(AbstractClientPlayer player, float partial);
    }

    private PlayerAnimatorBridge() {}

    public static void install(Source source, Predicate<AbstractClientPlayer> ownHands) {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register(
                (player, stack) -> stack.addAnimLayer(PRIORITY, new Layer(player, source, ownHands)));
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        private final Source source;
        private final Predicate<AbstractClientPlayer> ownHands;
        private BodyPose pose = new BodyPose();

        Layer(AbstractClientPlayer player, Source source, Predicate<AbstractClientPlayer> ownHands) {
            this.ownHands = ownHands;
            this.player = player;
            this.source = source;
        }

        @Override
        public boolean isActive() {
            return !source.pose(player, 0).empty();
        }

        @Override
        public void setupAnim(float partial) {
            pose = source.pose(player, partial);
        }

        @Override
        public Vec3f get3DTransform(String part, TransformType type, float partial, Vec3f value) {
            Bone bone = PARTS.get(part);
            if (bone == null || pose.empty()) return value;
            Vector3f v = new Vector3f(value.getX(), value.getY(), value.getZ());
            if (type == TransformType.POSITION) pose.position(bone, v);
            else if (type == TransformType.ROTATION) pose.rotation(bone, v);
            else return value;
            return new Vec3f(v.x, v.y, v.z);
        }

        @Override
        public FirstPersonMode getFirstPersonMode(float partial) {
            // asked before the model is posed, and in first person it is not posed at all otherwise
            return ownHands.test(player) || source.pose(player, partial).empty()
                    ? FirstPersonMode.NONE
                    : FirstPersonMode.THIRD_PERSON_MODEL;
        }

        @Override
        public FirstPersonConfiguration getFirstPersonConfiguration(float partial) {
            return new FirstPersonConfiguration(true, true, true, true);
        }
    }
}
