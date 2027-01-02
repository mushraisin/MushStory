package dev.mce.editor;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Pull.Grip;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;

/**
 * Something of a body that can be picked in the pose editors (D45): a bone, a part of the face, or the
 * end of a limb, which takes the whole limb with it.
 *
 * @param feature what of the face can be put elsewhere and resized (D58)
 * @param depth how far to the right it stands in the tree
 */
record Part(String id, Bone bone, Face face, Feature feature, Grip end, int depth) {
    /** The fields of a key that tell about parts, each a map from the id of a part to three numbers. */
    static final List<String> FIELDS = List.of("rot", "pos", "face", "facePos", "faceSize");

    private static final V3 ONE = new V3(1, 1, 1);

    /** In the order of the tree: what hangs on something comes right after it. */
    static final List<Part> ALL = List.of(
            bone(Bone.ROOT, 0),
            bone(Bone.BODY, 1),
            bone(Bone.CHEST, 2),
            bone(Bone.HEAD, 3),
            face(Face.LOOK, Feature.LOOK),
            face(Face.LIDS, null),
            face(null, Feature.RIGHT_EYE),
            face(null, Feature.LEFT_EYE),
            face(Face.BROWS, null),
            face(null, Feature.RIGHT_BROW),
            face(null, Feature.LEFT_BROW),
            face(Face.MOUTH, Feature.MOUTH),
            face(Face.TEARS, null),
            face(Face.SKIN, null),
            face(Face.DROPS, null),
            bone(Bone.RIGHT_ARM, 3),
            bone(Bone.RIGHT_FOREARM, 4),
            end("right_hand", Grip.RIGHT_HAND, 5),
            bone(Bone.LEFT_ARM, 3),
            bone(Bone.LEFT_FOREARM, 4),
            end("left_hand", Grip.LEFT_HAND, 5),
            bone(Bone.RIGHT_LEG, 1),
            bone(Bone.RIGHT_SHIN, 2),
            end("right_foot", Grip.RIGHT_FOOT, 3),
            bone(Bone.LEFT_LEG, 1),
            bone(Bone.LEFT_SHIN, 2),
            end("left_foot", Grip.LEFT_FOOT, 3));

    private static Part bone(Bone b, int depth) {
        return new Part(b.id, b, null, null, null, depth);
    }

    private static Part face(Face f, Feature place) {
        return new Part(f != null ? f.id : place.id, null, f, place, null, 4);
    }

    private static Part end(String id, Grip g, int depth) {
        return new Part(id, null, null, null, g, depth);
    }

    static Part of(Bone b) {
        return ALL.stream().filter(p -> p.bone == b).findFirst().orElseThrow();
    }

    static Part of(Grip g) {
        return ALL.stream().filter(p -> p.end == g).findFirst().orElseThrow();
    }

    static Part of(Feature f) {
        return ALL.stream().filter(p -> p.feature == f).findFirst().orElseThrow();
    }

    /** What a part has that no key says anything about. */
    static V3 usual(String field) {
        return field.equals("faceSize") ? ONE : V3.ZERO;
    }

    /** The field to drag a point in says where something goes; tears and the like only have how much. */
    boolean pad() {
        return face != null && !face.sign();
    }

    boolean onFace() {
        return face != null || feature != null;
    }

    Component name() {
        return Component.translatable(
                (onFace() ? "mce.editor.face." : end != null ? "mce.editor.end." : "mce.editor.bone.") + id);
    }

    /** A joint only turns, other bones can be moved too. */
    boolean moves() {
        return end != null || bone != null && !bone.joint();
    }

    /** The three numbers a body has now for {@code field}, one of {@link #FIELDS}. */
    V3 now(BodyPose pose, String field) {
        return switch (field) {
            case "rot" -> pose.turned(bone);
            case "pos" -> pose.moved(bone);
            case "facePos" -> v3(pose.facePos(feature));
            case "faceSize" -> v3(pose.faceSize(feature));
            default -> v3(pose.face(face));
        };
    }

    private static V3 v3(Vector3f v) {
        return new V3(v.x, v.y, v.z);
    }
}
