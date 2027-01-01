package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * What somebody does at a word of a line (D147), like a remark in a play. How they look, stand, what is on
 * their face and in their hand stays until another remark changes it or the talk is over.
 *
 * @param at before which word, from 0; as many as there are words, or more: when all is said
 * @param who {@link #PLAYER} or a character; without it the one who speaks
 * @param to whom they look at or go to: {@link #PLAYER}, a character, {@link #AWAY} or {@link #DOWN}; who
 *     looks at nobody looks again at the one they speak to
 * @param pos a place instead of somebody, counted from {@code anchor}, else from where they stand
 * @param head only the head turns, the body stays
 * @param anim the pose, the movement, or for one who goes: how they go
 * @param seconds how long it is silent, or how long they sit or work there; what comes next waits for that too
 * @param speed of going
 * @param how what is done at a block
 * @param meanwhile what comes next, words too, does not wait until this is done
 * @param stays what is on the face stays after the talk too, until something else is told (D253)
 */
public record Cue(
        int at,
        Act act,
        Optional<String> who,
        Optional<String> to,
        Optional<V3> pos,
        Optional<String> anchor,
        boolean head,
        Optional<ResourceLocation> anim,
        Enums.Mood mood,
        Optional<ResourceLocation> item,
        Optional<Double> seconds,
        double speed,
        Enums.TalkView view,
        List<Action> does,
        Errand.How how,
        boolean meanwhile,
        boolean stays) {
    public static final String PLAYER = "player", AWAY = "away", DOWN = "down";

    private static final double PAUSE = 0.7;

    public enum Act {
        LOOK("look"),
        /** Stands or sits so; without a movement as usual again. */
        POSE("pose"),
        /** One movement, then as before. */
        MOVE("move"),
        FACE("face"),
        /** Has a thing in the hand; without one the hand is empty again. */
        HOLD("hold"),
        GO("go"),
        /** Goes to a block and does something there: sits down, opens it, works. */
        USE("use"),
        /** Gives a thing into the hands of somebody. */
        GIVE("give"),
        /** Takes a thing out of the hands of somebody, or out of the pockets of the player. */
        TAKE("take"),
        /** Is there from now on; before, they were not or were somewhere else. */
        COME("come"),
        /** Goes there and is no more to be seen. */
        LEAVE("leave"),
        /** Goes along with somebody until it is told otherwise. */
        FOLLOW("follow"),
        /** Does its own things again: works, patrols, stands where it wants. */
        FREE("free"),
        /** Silence; with {@code who}: until this one has done all they were sent for. */
        WAIT("wait"),
        VIEW("view"),
        /** Anything a story can do. */
        DO("do");

        public static final Codec<Act> CODEC = Primitives.enumOf(values(), a -> a.id);
        public final String id;

        Act(String id) {
            this.id = id;
        }

        /** Is done by a body. */
        public boolean body() {
            return ordinal() <= FREE.ordinal();
        }
    }

    /** Three fields read as one: a codec group holds 16 at most. */
    private record Way(Errand.How how, boolean meanwhile, boolean stays) {
        static final MapCodec<Way> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("how", Errand.How.CODEC, Errand.How.AUTO).forGetter(Way::how),
                        opt("meanwhile", Codec.BOOL, false).forGetter(Way::meanwhile),
                        opt("stays", Codec.BOOL, false).forGetter(Way::stays))
                .apply(i, Way::new));
    }

    public static final Codec<Cue> CODEC = RecordCodecBuilder.create(i -> i.group(
                    opt("at", Primitives.intRange(0, 1000), 0).forGetter(Cue::at),
                    req("act", Act.CODEC).forGetter(Cue::act),
                    opt("who", Codec.STRING).forGetter(Cue::who),
                    opt("to", Codec.STRING).forGetter(Cue::to),
                    opt("pos", V3.CODEC).forGetter(Cue::pos),
                    opt("anchor", Primitives.ANCHOR).forGetter(Cue::anchor),
                    opt("head", Codec.BOOL, false).forGetter(Cue::head),
                    opt("anim", Primitives.ID).forGetter(Cue::anim),
                    opt("mood", Enums.Mood.CODEC, Enums.Mood.NEUTRAL).forGetter(Cue::mood),
                    opt("item", Primitives.ID).forGetter(Cue::item),
                    opt("seconds", Primitives.doubleRange(0, 3600)).forGetter(Cue::seconds),
                    opt("speed", Primitives.doubleRange(0.05, 4), 0.8).forGetter(Cue::speed),
                    opt("view", Enums.TalkView.CODEC, Enums.TalkView.FACE).forGetter(Cue::view),
                    opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Cue::does),
                    Way.CODEC.forGetter(c -> new Way(c.how, c.meanwhile, c.stays)))
            .apply(i, Cue::of));

    private static Cue of(
            int at,
            Act act,
            Optional<String> who,
            Optional<String> to,
            Optional<V3> pos,
            Optional<String> anchor,
            boolean head,
            Optional<ResourceLocation> anim,
            Enums.Mood mood,
            Optional<ResourceLocation> item,
            Optional<Double> seconds,
            double speed,
            Enums.TalkView view,
            List<Action> does,
            Way way) {
        return new Cue(
                at, act, who, to, pos, anchor, head, anim, mood, item, seconds, speed, view, does, way.how,
                way.meanwhile, way.stays);
    }

    /** In the order they happen. */
    public static List<Cue> sorted(List<Cue> cues) {
        return cues.stream().sorted(Comparator.comparingInt(Cue::at)).toList();
    }

    /** What comes next, words too, waits until it is done. */
    public boolean holds() {
        return switch (act) {
            case GO, USE, LEAVE, GIVE, TAKE -> !meanwhile;
            case WAIT -> who.isPresent();
            default -> false;
        };
    }

    /** How many ticks nobody goes on speaking. */
    public int pause() {
        return act == Act.WAIT && who.isEmpty() ? (int) Math.round(seconds.orElse(PAUSE) * 20) : 0;
    }
}
