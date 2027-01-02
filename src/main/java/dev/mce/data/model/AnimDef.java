package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A body animation for players and player-model characters (DATA_FORMAT §8a, D23). Each key is a
 * pose; a bone moves between the keys that mention it, and bones nobody mentions keep doing what
 * the game does with them (so a walking character can wave).
 *
 * @param length in ticks
 * @param hold stays in the last pose instead of returning to normal
 * @param blend ticks to slide in and out of the animation
 * @param into for a pose that lives on: how many ticks the way into it takes (D149). It is shown once, what comes after it
 *     again and again, and back to normal the body goes the same way
 * @param rest what of the body lies on a block, so that a character goes exactly there first (D164)
 * @param stride for a walk or a run: how many blocks one loop goes, so that the feet do not slide (D144)
 */
public record AnimDef(
        int length,
        boolean loop,
        boolean hold,
        int blend,
        List<Key> keys,
        List<Event> events,
        List<Bind> binds,
        double stride,
        int into,
        Optional<Rest> rest) {
    /** As far as the walks of the mod went before they could say it themselves. */
    public static final double STRIDE = 2;

    public AnimDef(
            int length, boolean loop, boolean hold, int blend, List<Key> keys, List<Event> events, List<Bind> binds) {
        this(length, loop, hold, blend, keys, events, binds, STRIDE, 0, Optional.empty());
    }

    public AnimDef(int length, boolean loop, boolean hold, int blend, List<Key> keys, List<Event> events) {
        this(length, loop, hold, blend, keys, events, List.of());
    }

    /**
     * @param side what touches it
     * @param gap from the middle between the feet to the side of the block, in pixels of the body; empty: as the pose has it
     * @param high how high above the ground it is touched; for a table: where its top is; empty: as the pose has it
     */
    public record Rest(Side side, Optional<Double> gap, Optional<Double> high) {
        public enum Side {
            BACK("back", 180),
            RIGHT("right", -90),
            LEFT("left", 90),
            FRONT("front", 0),
            /** The hands lie on it and nothing stands on top. */
            TABLE("table", 0);

            public static final Codec<Side> CODEC = Primitives.enumOf(values(), s -> s.id);
            public final String id;
            /** From the way to the block to the way they look. */
            public final int turn;

            Side(String id, int turn) {
                this.id = id;
                this.turn = turn;
            }
        }

        public static final Codec<Rest> CODEC = StrictCodec.of(RecordCodecBuilder.<Rest>mapCodec(i -> i.group(
                        req("side", Side.CODEC).forGetter(Rest::side),
                        opt("gap", Primitives.doubleRange(0, 32)).forGetter(Rest::gap),
                        opt("high", Primitives.doubleRange(1, 40)).forGetter(Rest::high))
                .apply(i, Rest::new)));
    }

    /** How long one round takes. */
    public int round() {
        return Math.max(1, length - into);
    }

    /** The moment that is shown so many ticks after the beginning. */
    public double at(double ticks, boolean again) {
        if (!again) return Math.min(ticks, length);
        return ticks < into ? ticks : into + (ticks - into) % round();
    }

    /** The way back out of a pose, or null for what has no way in. */
    public AnimDef out() {
        if (into <= 0) return null;
        List<Key> back = keys.stream()
                .filter(k -> k.t() <= into)
                .map(k -> new Key(into - k.t(), k.ease(), k.rot(), k.pos(), k.face(), k.facePos(), k.faceSize()))
                .toList()
                .reversed();
        return new AnimDef(into, false, false, Math.clamp(blend, 1, Math.max(1, into / 2)), back, List.of());
    }

    /** The end of an arm or a leg. */
    public enum Limb {
        RIGHT_HAND("right_hand"),
        LEFT_HAND("left_hand"),
        RIGHT_FOOT("right_foot"),
        LEFT_FOOT("left_foot");

        public final String id;

        Limb(String id) {
            this.id = id;
        }

        static final Codec<Limb> CODEC = Primitives.enumOf(values(), l -> l.id);
    }

    /**
     * A hand or a foot that stays at a spot whatever the rest of the body does (D47).
     *
     * @param to the bone that carries the spot; without one it is the ground
     * @param at pixels from the start of that bone, or from between the feet: to the right, up, forward
     * @param until the end of the animation when it is not there
     */
    public record Bind(Limb part, Optional<Bone> to, V3 at, int from, Optional<Integer> until, int blend) {
        private static final String GROUND = "ground";
        private static final Codec<Optional<Bone>> TO = Codec.STRING.comapFlatMap(
                s -> s.equals(GROUND)
                        ? DataResult.success(Optional.empty())
                        : Bone.CODEC
                                .parse(JsonOps.INSTANCE, new JsonPrimitive(s))
                                .map(Optional::of),
                b -> b.map(x -> x.id).orElse(GROUND));

        static final Codec<Bind> CODEC = StrictCodec.of(RecordCodecBuilder.<Bind>mapCodec(i -> i.group(
                        req("part", Limb.CODEC).forGetter(Bind::part),
                        req("to", TO).forGetter(Bind::to),
                        req("at", V3.CODEC).forGetter(Bind::at),
                        opt("from", Primitives.TICKS, 0).forGetter(Bind::from),
                        opt("until", Primitives.TICKS).forGetter(Bind::until),
                        opt("blend", Primitives.intRange(0, 100), 4).forGetter(Bind::blend))
                .apply(i, Bind::new)));
    }

    /**
     * Bones; {@code root} carries everything, {@code body} turns at the waist and {@code chest} in
     * the middle of the back, both carry the head and arms. Forearms and shins bend at the joint.
     */
    public enum Bone {
        ROOT("root"),
        BODY("body"),
        CHEST("chest"),
        HEAD("head"),
        RIGHT_ARM("right_arm"),
        RIGHT_FOREARM("right_forearm"),
        LEFT_ARM("left_arm"),
        LEFT_FOREARM("left_forearm"),
        RIGHT_LEG("right_leg"),
        RIGHT_SHIN("right_shin"),
        LEFT_LEG("left_leg"),
        LEFT_SHIN("left_shin");

        public final String id;

        Bone(String id) {
            this.id = id;
        }

        /** Bends in the middle of another part (D24): has a turn but no place of its own. */
        public boolean joint() {
            return this == CHEST
                    || this == RIGHT_FOREARM
                    || this == LEFT_FOREARM
                    || this == RIGHT_SHIN
                    || this == LEFT_SHIN;
        }

        public static final Codec<Bone> CODEC = Primitives.enumOf(values(), b -> b.id);
    }

    /** How much of the body a scene takes from an animation (D25). */
    public enum Part {
        ALL("all"),
        UPPER("upper"),
        LOWER("lower"),
        FACE("face");

        public final String id;

        Part(String id) {
            this.id = id;
        }

        public static final Codec<Part> CODEC = Primitives.enumOf(values(), p -> p.id);
    }

    /**
     * Parts of the face (D24), three numbers each, -1..1: {@code look} right, up; {@code lids} how
     * closed the right and the left one are; {@code brows} height of the right and the left, anger;
     * {@code mouth} open, smile, width.
     */
    public enum Face {
        LOOK("look"),
        LIDS("lids"),
        BROWS("brows"),
        MOUTH("mouth"),
        /** How wet the eyes are, then how much runs from the right and from the left one (D264). */
        TEARS("tears"),
        /** Pale below zero and a blush above it, a shadow over the eyes, rings under them. */
        SKIN("skin"),
        /** Sweat, blood from the nose, blood from the mouth. */
        DROPS("drops");

        public final String id;

        /** Something on the face, not a movement of it: only how much there is. */
        public boolean sign() {
            return this == TEARS || this == SKIN || this == DROPS;
        }

        /** How low a number goes: a sign is there or not, only the skin can be pale as well as red. */
        public double least(int axis) {
            return sign() && !(this == SKIN && axis == 0) ? 0 : -1;
        }

        Face(String id) {
            this.id = id;
        }

        public static final Codec<Face> CODEC = Primitives.enumOf(values(), f -> f.id);
    }

    /**
     * What on a face can be put elsewhere and made bigger or smaller (D58); left and right are the
     * character's own. {@code look} are the pupils: they only have a size, {@link Face#LOOK} moves them.
     */
    public enum Feature {
        LOOK("look"),
        RIGHT_EYE("right_eye"),
        LEFT_EYE("left_eye"),
        RIGHT_BROW("right_brow"),
        LEFT_BROW("left_brow"),
        MOUTH("mouth");

        public final String id;

        Feature(String id) {
            this.id = id;
        }

        public static final Codec<Feature> CODEC = Primitives.enumOf(values(), f -> f.id);
    }

    /**
     * @param rot degrees: x (minus lifts an arm or leg forward, plus nods down), y (turn), z (to the side)
     * @param pos pixels (16 = a block): to the right, up, forward
     * @param facePos to the right, up in pixels of the face (it has 8x8), then degrees
     * @param faceSize how wide and how tall, 1 is as in the skin; the third number means nothing
     */
    public record Key(
            int t,
            Easing ease,
            Map<Bone, V3> rot,
            Map<Bone, V3> pos,
            Map<Face, V3> face,
            Map<Feature, V3> facePos,
            Map<Feature, V3> faceSize) {
        public Key(int t, Easing ease, Map<Bone, V3> rot, Map<Bone, V3> pos, Map<Face, V3> face) {
            this(t, ease, rot, pos, face, Map.of(), Map.of());
        }

        static final MapCodec<Map<Bone, V3>> ROT = opt("rot", Codec.unboundedMap(Bone.CODEC, V3.CODEC), Map.of());
        static final MapCodec<Map<Bone, V3>> POS = opt("pos", Codec.unboundedMap(Bone.CODEC, V3.CODEC), Map.of());
        static final MapCodec<Map<Face, V3>> FACE = opt("face", Codec.unboundedMap(Face.CODEC, V3.CODEC), Map.of());
        static final MapCodec<Map<Feature, V3>> FACE_POS =
                opt("facePos", Codec.unboundedMap(Feature.CODEC, V3.CODEC), Map.of());
        static final MapCodec<Map<Feature, V3>> FACE_SIZE =
                opt("faceSize", Codec.unboundedMap(Feature.CODEC, V3.CODEC), Map.of());

        static final Codec<Key> CODEC = StrictCodec.of(RecordCodecBuilder.<Key>mapCodec(i -> i.group(
                        req("t", Primitives.TICKS).forGetter(Key::t),
                        opt("ease", Easing.CODEC, Easing.EASE_IN_OUT).forGetter(Key::ease),
                        ROT.forGetter(Key::rot),
                        POS.forGetter(Key::pos),
                        FACE.forGetter(Key::face),
                        FACE_POS.forGetter(Key::facePos),
                        FACE_SIZE.forGetter(Key::faceSize))
                .apply(i, Key::new)));
    }

    /**
     * Something heard, felt or seen at an exact tick of the animation.
     *
     * @param effect an effect of the story (D62), on the body or at a spot of it
     */
    public record Event(
            int t,
            Optional<ResourceLocation> sound,
            double volume,
            Optional<ResourceLocation> particle,
            int count,
            double shake,
            Optional<ResourceLocation> effect,
            Optional<Contact> at) {
        static final Codec<Event> CODEC = StrictCodec.of(RecordCodecBuilder.<Event>mapCodec(i -> i.group(
                        req("t", Primitives.TICKS).forGetter(Event::t),
                        opt("sound", Primitives.ID).forGetter(Event::sound),
                        opt("volume", Primitives.doubleRange(0, 4), 1.0).forGetter(Event::volume),
                        opt("particle", Primitives.ID).forGetter(Event::particle),
                        opt("count", Primitives.intRange(1, 200), 8).forGetter(Event::count),
                        opt("shake", Primitives.doubleRange(0, 2), 0.0).forGetter(Event::shake),
                        opt("effect", Primitives.ID).forGetter(Event::effect),
                        opt("at", Contact.CODEC).forGetter(Event::at))
                .apply(i, Event::new)));
    }

    public static final Codec<AnimDef> CODEC = StrictCodec.of(RecordCodecBuilder.<AnimDef>mapCodec(i -> i.group(
                    req("length", Primitives.intRange(1, 72000)).forGetter(AnimDef::length),
                    opt("loop", Codec.BOOL, false).forGetter(AnimDef::loop),
                    opt("hold", Codec.BOOL, false).forGetter(AnimDef::hold),
                    opt("blend", Primitives.intRange(0, 100), 5).forGetter(AnimDef::blend),
                    req("keys", IndexedListCodec.of(Key.CODEC, 1, 512)).forGetter(AnimDef::keys),
                    opt("events", IndexedListCodec.of(Event.CODEC), List.<Event>of())
                            .forGetter(AnimDef::events),
                    opt("binds", IndexedListCodec.of(Bind.CODEC), List.<Bind>of())
                            .forGetter(AnimDef::binds),
                    opt("stride", Primitives.doubleRange(0.2, 20), STRIDE).forGetter(AnimDef::stride),
                    opt("into", Primitives.TICKS, 0).forGetter(AnimDef::into),
                    opt("rest", Rest.CODEC).forGetter(AnimDef::rest))
            .apply(i, AnimDef::new)));
}
