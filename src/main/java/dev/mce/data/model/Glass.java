package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A mirror or a window on a wall that may show something else than there is (D113).
 *
 * @param pos from there one looks at the wall it hangs on; without a place and an anchor the player does
 * @param turn to look aside from there, in degrees
 * @param look what the glass and its frame are like
 * @param shows what the reflection of a player is like
 * @param npc whose reflection it is, for {@link Shows#OTHER}
 * @param late seconds the reflection is behind, for {@link Shows#LATE}
 * @param guest somebody who is seen behind the player only in the mirror
 * @param room another place is seen in it: a copy of this room, or what is behind a window
 * @param looks seconds of looking into it until {@code then} runs
 */
public record Glass(
        boolean on,
        String name,
        Kind kind,
        Optional<String> anchor,
        Optional<V3> pos,
        double turn,
        int wide,
        int tall,
        Look look,
        Shows shows,
        Optional<ResourceLocation> npc,
        double late,
        Optional<ResourceLocation> guest,
        Optional<String> room,
        double looks,
        List<Action> then)
        implements Own {
    public enum Kind {
        MIRROR("mirror"),
        WINDOW("window");

        public static final Codec<Kind> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Kind(String id) {
            this.id = id;
        }
    }

    public enum Pane {
        CLEAN("clean"),
        OLD("old"),
        /** Every shard shows a little more to the side. */
        CRACKED("cracked");

        public static final Codec<Pane> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Pane(String id) {
            this.id = id;
        }
    }

    public enum Border {
        CARVED("carved"),
        PLAIN("plain"),
        NONE("none");

        public static final Codec<Border> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Border(String id) {
            this.id = id;
        }
    }

    /** What it does when somebody has looked into it for long enough (D287). */
    public enum Does {
        NOTHING("nothing"),
        /** Words come on the glass, as if a finger wrote them from within. */
        WRITES("writes"),
        /** Who is in it reaches out of it. */
        REACHES("reaches"),
        BREAKS("breaks");

        public static final Codec<Does> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Does(String id) {
            this.id = id;
        }
    }

    /**
     * @param frame the block the frame is made of
     * @param does what it does before {@link Glass#then}
     * @param words what is written on it, for {@link Does#WRITES}
     */
    public record Look(Pane glass, Border border, Optional<ResourceLocation> frame, Does does, Optional<String> words) {
        static final MapCodec<Look> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("glass", Pane.CODEC, Pane.OLD).forGetter(Look::glass),
                        opt("border", Border.CODEC, Border.CARVED).forGetter(Look::border),
                        opt("frame", Primitives.ID).forGetter(Look::frame),
                        opt("does", Does.CODEC, Does.NOTHING).forGetter(Look::does),
                        opt("words", Primitives.TEXT_KEY).forGetter(Look::words))
                .apply(i, Look::new));
    }

    public enum Shows {
        SAME("same"),
        NOBODY("nobody"),
        OTHER("other"),
        LATE("late"),
        /** It stays where it was when the player came. */
        STILL("still"),
        /** The player sees their own back. */
        BACK("back");

        public static final Codec<Shows> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Shows(String id) {
            this.id = id;
        }
    }

    @Override
    public String type() {
        return "glass";
    }

    @Override
    public void look(Seen s) {
        npc.ifPresent(n -> s.npc("npc", n));
        guest.ifPresent(n -> s.npc("guest", n));
        look.frame.ifPresent(f -> s.item("frame", f));
        s.actions("then", then);
        if (on && look.does == Does.WRITES && look.words.isEmpty()) s.error("words", "no_words", "nothing to write on it");
        if (kind == Kind.WINDOW && room.isEmpty() && on) s.error("room", "nowhere", "a window needs a place to show");
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "glass",
                RecordCodecBuilder.<Glass>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Glass::on),
                                opt("name", Codec.STRING, "").forGetter(Glass::name),
                                opt("kind", Kind.CODEC, Kind.MIRROR).forGetter(Glass::kind),
                                opt("anchor", Primitives.ANCHOR).forGetter(Glass::anchor),
                                opt("pos", V3.CODEC).forGetter(Glass::pos),
                                opt("turn", Primitives.doubleRange(-360, 360), 0.0)
                                        .forGetter(Glass::turn),
                                opt("wide", Codec.intRange(1, 8), 2).forGetter(Glass::wide),
                                opt("tall", Codec.intRange(1, 6), 3).forGetter(Glass::tall),
                                Look.CODEC.forGetter(Glass::look),
                                opt("shows", Shows.CODEC, Shows.SAME).forGetter(Glass::shows),
                                opt("npc", Primitives.ID).forGetter(Glass::npc),
                                opt("late", Primitives.doubleRange(0.1, 10), 1.5)
                                        .forGetter(Glass::late),
                                opt("guest", Primitives.ID).forGetter(Glass::guest),
                                opt("room", Primitives.LOCAL).forGetter(Glass::room),
                                opt("looks", Primitives.doubleRange(0, 60), 2.0).forGetter(Glass::looks),
                                opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Glass::then))
                        .apply(i, Glass::new)));
    }
}
