package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.AnimDef.Part;
import dev.mce.data.model.Contact;
import dev.mce.data.model.V3;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

/** Other forms of an animation for scenes (D25): only a part of the body, seen in a mirror, another blend. */
public final class AnimVariants {
    private static final Set<Bone> LOWER =
            EnumSet.of(Bone.ROOT, Bone.BODY, Bone.RIGHT_LEG, Bone.RIGHT_SHIN, Bone.LEFT_LEG, Bone.LEFT_SHIN);

    private AnimVariants() {}

    public static AnimDef of(AnimDef def, Part part, boolean mirror, Optional<Integer> blend) {
        if (part == Part.ALL && !mirror && blend.isEmpty()) return def;
        var keys = def.keys().stream()
                .map(k -> {
                    AnimDef.Key cut = cut(k, part);
                    return mirror ? mirror(cut) : cut;
                })
                .toList();
        return new AnimDef(
                def.length(),
                def.loop(),
                def.hold(),
                blend.orElse(def.blend()),
                keys,
                mirror ? def.events().stream().map(AnimVariants::other).toList() : def.events(),
                binds(def, part, mirror),
                def.stride(),
                def.into(),
                def.rest().map(r -> mirror ? other(r) : r));
    }

    private static AnimDef.Rest other(AnimDef.Rest r) {
        AnimDef.Rest.Side side =
                switch (r.side()) {
                    case LEFT -> AnimDef.Rest.Side.RIGHT;
                    case RIGHT -> AnimDef.Rest.Side.LEFT;
                    default -> r.side();
                };
        return new AnimDef.Rest(side, r.gap(), r.high());
    }

    /** The same on the other side of the body. */
    private static AnimDef.Event other(AnimDef.Event e) {
        return new AnimDef.Event(
                e.t(),
                e.sound(),
                e.volume(),
                e.particle(),
                e.count(),
                e.shake(),
                e.effect(),
                e.at().map(Contact::other));
    }

    private static List<AnimDef.Bind> binds(AnimDef def, Part part, boolean mirror) {
        return def.binds().stream()
                .filter(b -> part == Part.ALL
                        || part != Part.FACE
                                && (part == Part.UPPER) == Binds.grip(b.part()).arm())
                .map(b -> !mirror
                        ? b
                        : new AnimDef.Bind(
                                switch (b.part()) {
                                    case RIGHT_HAND -> AnimDef.Limb.LEFT_HAND;
                                    case LEFT_HAND -> AnimDef.Limb.RIGHT_HAND;
                                    case RIGHT_FOOT -> AnimDef.Limb.LEFT_FOOT;
                                    case LEFT_FOOT -> AnimDef.Limb.RIGHT_FOOT;
                                },
                                b.to().map(AnimVariants::other),
                                new V3(-b.at().x(), b.at().y(), b.at().z()),
                                b.from(),
                                b.until(),
                                b.blend()))
                .toList();
    }

    private static AnimDef.Key cut(AnimDef.Key k, Part part) {
        return switch (part) {
            case ALL -> k;
            case FACE -> new AnimDef.Key(k.t(), k.ease(), Map.of(), Map.of(), k.face(), k.facePos(), k.faceSize());
            case UPPER ->
                new AnimDef.Key(
                        k.t(),
                        k.ease(),
                        bones(k.rot(), false),
                        bones(k.pos(), false),
                        k.face(),
                        k.facePos(),
                        k.faceSize());
            case LOWER -> new AnimDef.Key(k.t(), k.ease(), bones(k.rot(), true), bones(k.pos(), true), Map.of());
        };
    }

    private static Map<Bone, V3> bones(Map<Bone, V3> all, boolean lower) {
        Map<Bone, V3> out = new EnumMap<>(Bone.class);
        all.forEach((b, v) -> {
            if (LOWER.contains(b) == lower) out.put(b, v);
        });
        return out;
    }

    private static AnimDef.Key mirror(AnimDef.Key k) {
        Map<Face, V3> face = new EnumMap<>(Face.class);
        k.face()
                .forEach((f, v) -> face.put(
                        f,
                        switch (f) {
                            case LOOK -> new V3(-v.x(), v.y(), v.z());
                            case LIDS, BROWS -> new V3(v.y(), v.x(), v.z());
                            case TEARS -> new V3(v.x(), v.z(), v.y());
                            case MOUTH, SKIN, DROPS -> v;
                        }));
        return new AnimDef.Key(
                k.t(),
                k.ease(),
                swap(k.rot(), v -> new V3(v.x(), -v.y(), -v.z())),
                swap(k.pos(), v -> new V3(-v.x(), v.y(), v.z())),
                face,
                features(k.facePos(), v -> new V3(-v.x(), v.y(), -v.z())),
                features(k.faceSize(), v -> v));
    }

    private static Map<Feature, V3> features(Map<Feature, V3> all, UnaryOperator<V3> flip) {
        Map<Feature, V3> out = new EnumMap<>(Feature.class);
        all.forEach((f, v) -> out.put(other(f), flip.apply(v)));
        return out;
    }

    /** The same on the other side of the face. */
    public static Feature other(Feature f) {
        return switch (f) {
            case RIGHT_EYE -> Feature.LEFT_EYE;
            case LEFT_EYE -> Feature.RIGHT_EYE;
            case RIGHT_BROW -> Feature.LEFT_BROW;
            case LEFT_BROW -> Feature.RIGHT_BROW;
            case LOOK, MOUTH -> f;
        };
    }

    private static Map<Bone, V3> swap(Map<Bone, V3> all, UnaryOperator<V3> flip) {
        Map<Bone, V3> out = new EnumMap<>(Bone.class);
        all.forEach((b, v) -> out.put(other(b), flip.apply(v)));
        return out;
    }

    /** The same bone on the other side. */
    public static Bone other(Bone b) {
        return switch (b) {
            case RIGHT_ARM -> Bone.LEFT_ARM;
            case LEFT_ARM -> Bone.RIGHT_ARM;
            case RIGHT_FOREARM -> Bone.LEFT_FOREARM;
            case LEFT_FOREARM -> Bone.RIGHT_FOREARM;
            case RIGHT_LEG -> Bone.LEFT_LEG;
            case LEFT_LEG -> Bone.RIGHT_LEG;
            case RIGHT_SHIN -> Bone.LEFT_SHIN;
            case LEFT_SHIN -> Bone.RIGHT_SHIN;
            default -> b;
        };
    }
}
