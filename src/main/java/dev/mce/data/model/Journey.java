package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** The story goes on somewhere else: the player and the characters are there without the way (D169). */
public final class Journey {
    private Journey() {}

    /** What is done at once. */
    public sealed interface Step extends Action.Kit permits Stand, Signal, Word, Wear, Face, Dress {}

    /**
     * It gets dark, and when it is light again some time has gone by.
     *
     * @param text large words in the dark, {@code sub} a small line over them
     * @param anchor where the player is then; without it and without {@code pos} they stay where they are
     * @param turn where they look, in degrees from the direction of the place
     * @param with who else is there; who has no place of their own stands beside the player
     * @param hour the hour it is then
     * @param all other players who stand near come along
     * @param look what is seen meanwhile
     * @param dark how many seconds it lasts
     * @param fade seconds to get dark, and as many to get light
     * @param does what happens in the dark
     * @param then what happens when it is light
     */
    public record Skip(
            Optional<String> text,
            Optional<String> sub,
            Optional<String> anchor,
            Optional<V3> pos,
            Optional<Double> turn,
            List<Stand> with,
            Optional<Double> hour,
            Optional<Enums.Weather> weather,
            boolean all,
            Look look,
            Optional<Double> dark,
            double fade,
            List<Action> does,
            List<Action> then)
            implements Own {
        public String type() {
            return "skip";
        }

        public boolean elsewhere() {
            return anchor.isPresent() || pos.isPresent();
        }

        /** Words need time to be read. */
        public double lasts() {
            return dark.orElse(text.isPresent() || sub.isPresent() ? 4.5 : 2);
        }

        /** What another player who comes along has of it. */
        public Skip along() {
            return new Skip(
                    text,
                    sub,
                    anchor,
                    pos,
                    turn,
                    List.of(),
                    Optional.empty(),
                    Optional.empty(),
                    false,
                    look,
                    dark,
                    fade,
                    List.of(),
                    List.of());
        }

        @Override
        public void look(Seen s) {
            text.ifPresent(t -> s.text("text", t));
            sub.ifPresent(t -> s.text("sub", t));
            for (int i = 0; i < with.size(); i++) with.get(i).look(s, "with[" + i + "].");
            s.actions("do", does);
            s.actions("then", then);
        }
    }

    public enum Look {
        /** Only the dark, and steps in it. */
        DARK("dark");

        public final String id;

        Look(String id) {
            this.id = id;
        }

        public static final Codec<Look> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum How {
        /** The one there is comes here; if there is none, one appears. */
        HERE("here"),
        /** One more of them. */
        MORE("more"),
        AWAY("away");

        public final String id;

        How(String id) {
            this.id = id;
        }

        public static final Codec<How> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /**
     * A character is put somewhere at once, or leaves the world.
     *
     * @param pos in the space of {@code anchor}; without both they stand before the player
     * @param turn where they look, in degrees from the direction of the place; else to the player
     * @param anim what they do there
     */
    public record Stand(
            ResourceLocation npc,
            How how,
            Optional<V3> pos,
            Optional<String> anchor,
            Optional<Double> turn,
            Optional<ResourceLocation> anim)
            implements Step {
        static final MapCodec<Stand> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        req("npc", Primitives.ID).forGetter(Stand::npc),
                        opt("how", How.CODEC, How.HERE).forGetter(Stand::how),
                        opt("pos", V3.CODEC).forGetter(Stand::pos),
                        opt("anchor", Primitives.ANCHOR).forGetter(Stand::anchor),
                        opt("turn", Primitives.doubleRange(-360, 360)).forGetter(Stand::turn),
                        opt("anim", Primitives.ID).forGetter(Stand::anim))
                .apply(i, Stand::new));

        public String type() {
            return "stand";
        }

        /** Where a walk ends. */
        public static Stand at(Action.Walk w) {
            return new Stand(
                    w.npc(), How.HERE, Optional.of(w.pos()), w.anchor(), Optional.empty(), Optional.empty());
        }

        /** Whether the author has said where. */
        public boolean placed() {
            return pos.isPresent() || anchor.isPresent();
        }

        public void look(Play.Seen s, String at) {
            s.npc(at + "npc", npc);
            anim.ifPresent(a -> s.anim(at + "anim", npc, a));
        }
    }

    /**
     * Events that wait for this signal happen (D178).
     *
     * @param all for every player, not only for this one
     */
    public record Signal(String name, boolean all) implements Step {
        static final MapCodec<Signal> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        req("name", Primitives.LOCAL).forGetter(Signal::name),
                        opt("all", Codec.BOOL, false).forGetter(Signal::all))
                .apply(i, Signal::new));

        public String type() {
            return "signal";
        }
    }

    /** A character puts on other clothes: these items and nothing else, each where it belongs (D249). */
    public record Wear(ResourceLocation npc, List<ResourceLocation> wears) implements Step {
        static final MapCodec<Wear> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        req("npc", Primitives.ID).forGetter(Wear::npc),
                        opt("wears", IndexedListCodec.of(Primitives.ID), List.<ResourceLocation>of())
                                .forGetter(Wear::wears))
                .apply(i, Wear::new));

        public String type() {
            return "wear";
        }
    }

    /**
     * What is on the face of a character from now on, or for some seconds (D253).
     *
     * @param mood without it and without {@code anim}: the usual look again
     * @param anim an animation of the face instead of a mood
     */
    public record Face(
            ResourceLocation npc, Optional<Enums.Mood> mood, Optional<ResourceLocation> anim, Optional<Double> seconds)
            implements Step {
        static final MapCodec<Face> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        req("npc", Primitives.ID).forGetter(Face::npc),
                        opt("mood", Enums.Mood.CODEC).forGetter(Face::mood),
                        opt("anim", Primitives.ID).forGetter(Face::anim),
                        opt("seconds", Primitives.doubleRange(0, 3600)).forGetter(Face::seconds))
                .apply(i, Face::new));

        public String type() {
            return "face";
        }
    }

    /**
     * Somebody looks another way from now on, in the story of this player: other clothes, a disguise, a beast (D268).
     *
     * @param npc nobody: the player, or the character they play now
     * @param model without it: as usual again
     */
    public record Dress(Optional<ResourceLocation> npc, Optional<NpcDef.Model> model) implements Step {
        static final MapCodec<Dress> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("npc", Primitives.ID).forGetter(Dress::npc),
                        opt("model", Codec.lazyInitialized(() -> NpcDef.MODEL_CODEC)).forGetter(Dress::model))
                .apply(i, Dress::new));

        public String type() {
            return "dress";
        }
    }

    /**
     * The player writes a word of their own, and the story keeps it (D179).
     *
     * @param into the variable that keeps it
     * @param longest so many letters
     */
    public record Word(String text, ResourceLocation into, int longest, List<Action> then) implements Step {
        static final MapCodec<Word> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        req("text", Primitives.TEXT_KEY).forGetter(Word::text),
                        req("into", Primitives.ID).forGetter(Word::into),
                        opt("longest", Primitives.intRange(1, 32), 16).forGetter(Word::longest),
                        opt("then", Reel.NESTED, List.<Action>of())
                                .forGetter(Word::then))
                .apply(i, Word::new));

        public String type() {
            return "word";
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add("stand", Stand.MAP)
                .add("signal", Signal.MAP)
                .add("word", Word.MAP)
                .add("wear", Wear.MAP)
                .add("face", Face.MAP)
                .add("dress", Dress.MAP)
                .add(
                        "skip",
                        RecordCodecBuilder.<Skip>mapCodec(i -> i.group(
                                        opt("text", Primitives.TEXT_KEY).forGetter(Skip::text),
                                        opt("sub", Primitives.TEXT_KEY).forGetter(Skip::sub),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Skip::anchor),
                                        opt("pos", V3.CODEC).forGetter(Skip::pos),
                                        opt("turn", Primitives.doubleRange(-360, 360))
                                                .forGetter(Skip::turn),
                                        opt("with", IndexedListCodec.of(Stand.MAP.codec(), 0, 16), List.<Stand>of())
                                                .forGetter(Skip::with),
                                        opt("hour", Primitives.doubleRange(0, 24))
                                                .forGetter(Skip::hour),
                                        opt("weather", Enums.Weather.CODEC).forGetter(Skip::weather),
                                        opt("all", Codec.BOOL, true).forGetter(Skip::all),
                                        opt("look", Look.CODEC, Look.DARK).forGetter(Skip::look),
                                        opt("dark", Primitives.doubleRange(0.2, 60))
                                                .forGetter(Skip::dark),
                                        opt("fade", Primitives.doubleRange(0, 10), 1.2)
                                                .forGetter(Skip::fade),
                                        opt("do", Reel.NESTED, List.<Action>of())
                                                .forGetter(Skip::does),
                                        opt("then", Reel.NESTED, List.<Action>of())
                                                .forGetter(Skip::then))
                                .apply(i, Skip::new)));
    }
}
