package dev.mce.client.npc;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.runtime.anim.BodyPose;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Moves the bones of a 3D model the way the engine moves people (D59): looking, walking and the
 * animations of the editor, for every bone whose name says what it is. What was added is taken back
 * before GeckoLib moves the model again, so nothing adds up.
 */
final class GeoBones {
    private static final Map<String, Bone> NAMES = Map.ofEntries(
            Map.entry("head", Bone.HEAD),
            Map.entry("body", Bone.BODY),
            Map.entry("torso", Bone.BODY),
            Map.entry("chest", Bone.CHEST),
            Map.entry("upperbody", Bone.CHEST),
            Map.entry("rightarm", Bone.RIGHT_ARM),
            Map.entry("leftarm", Bone.LEFT_ARM),
            Map.entry("rightforearm", Bone.RIGHT_FOREARM),
            Map.entry("leftforearm", Bone.LEFT_FOREARM),
            Map.entry("rightlowerarm", Bone.RIGHT_FOREARM),
            Map.entry("leftlowerarm", Bone.LEFT_FOREARM),
            Map.entry("rightleg", Bone.RIGHT_LEG),
            Map.entry("leftleg", Bone.LEFT_LEG),
            Map.entry("rightshin", Bone.RIGHT_SHIN),
            Map.entry("leftshin", Bone.LEFT_SHIN),
            Map.entry("rightlowerleg", Bone.RIGHT_SHIN),
            Map.entry("leftlowerleg", Bone.LEFT_SHIN));

    private record Was(GeoBone bone, float[] v) {}

    private final List<Was> before = new ArrayList<>();
    private final Map<Bone, GeoBone> known = new EnumMap<>(Bone.class);
    private final Map<String, GeoBone> all = new HashMap<>();

    /** "RightArm", "right_arm", "arm_r" and "bipedRightArm" are one and the same. */
    static Bone named(String name) {
        String s = name.replaceAll("^biped", "");
        s = s.replaceAll("(?i)[_ .-]r$", "_right").replaceAll("(?i)[_ .-]l$", "_left");
        s = s.replaceAll("(?i)^r[_ .-]", "right_").replaceAll("(?i)^l[_ .-]", "left_");
        s = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        if (s.endsWith("right")) s = "right" + s.substring(0, s.length() - 5);
        if (s.endsWith("left")) s = "left" + s.substring(0, s.length() - 4);
        return NAMES.get(s);
    }

    void of(BakedGeoModel model) {
        before.clear();
        known.clear();
        all.clear();
        model.topLevelBones().forEach(this::learn);
    }

    private void learn(GeoBone bone) {
        all.put(bone.getName(), bone);
        Bone b = named(bone.getName());
        if (b != null) known.putIfAbsent(b, bone);
        bone.getChildBones().forEach(this::learn);
    }

    /** Gives the bones back as GeckoLib left them. */
    void undo() {
        for (int i = before.size() - 1; i >= 0; i--) {
            Was w = before.get(i);
            float[] v = w.v();
            w.bone().updateRotation(v[0], v[1], v[2]);
            w.bone().updatePosition(v[3], v[4], v[5]);
            w.bone().updateScale(v[6], v[7], v[8]);
            w.bone().resetStateChanges();
        }
        before.clear();
    }

    GeoBone any(String name) {
        return all.get(name);
    }

    private void keep(GeoBone b) {
        before.add(new Was(b, new float[] {
            b.getRotX(), b.getRotY(), b.getRotZ(),
            b.getPosX(), b.getPosY(), b.getPosZ(),
            b.getScaleX(), b.getScaleY(), b.getScaleZ()
        }));
    }

    /** Every bone as the author drew it, for a scene that moves them itself. */
    void rest() {
        for (GeoBone b : all.values()) {
            keep(b);
            var s = b.getInitialSnapshot();
            b.updateRotation(s.getRotX(), s.getRotY(), s.getRotZ());
            b.updatePosition(0, 0, 0);
            b.updateScale(1, 1, 1);
        }
    }

    void look(float headYaw, float headPitch) {
        turn(Bone.HEAD, headPitch * Mth.DEG_TO_RAD, headYaw * Mth.DEG_TO_RAD, 0);
    }

    /** Swings arms and legs as the game does it for people. */
    void walk(float position, float amount) {
        float swing = Mth.cos(position * 0.6662f) * 1.4f * amount;
        turn(Bone.RIGHT_LEG, swing, 0, 0);
        turn(Bone.LEFT_LEG, -swing, 0, 0);
        turn(Bone.RIGHT_ARM, -swing * 0.7f, 0, 0);
        turn(Bone.LEFT_ARM, swing * 0.7f, 0, 0);
    }

    void pose(BodyPose pose) {
        for (Bone b : known.keySet()) {
            Vector3f r = pose.bend(b);
            if (r != null) turn(b, r.x, r.y, r.z);
        }
    }

    /** Radians with the signs of a part of a vanilla model; GeckoLib has X and Y the other way round. */
    private void turn(Bone which, float x, float y, float z) {
        GeoBone bone = known.get(which);
        if (bone == null) return;
        keep(bone);
        bone.updateRotation(bone.getRotX() - x, bone.getRotY() - y, bone.getRotZ() + z);
    }
}
