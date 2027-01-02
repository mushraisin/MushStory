package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;

/**
 * A building that moves between places of the world with all who stand on it (D279): a lift, a ferry, a drawbridge, a wall
 * that opens. It is there for everybody and stays what it is after the game was closed.
 *
 * @param on false takes the power away: the building stays where it is
 * @param called what other actions call it
 * @param anchor where the places are counted from
 * @param from a corner of the building, {@code to} the opposite one; without them the action is for one that is there
 * @param hinge the block it turns and tilts around; without it the middle of its floor
 * @param stops where it goes to, besides the place where it stands at first
 * @param go what moves it
 * @param stop it goes to this one; 0 is its first place
 * @param calls blocks that a player presses to move it: buttons, levers, any others
 * @param rests seconds at each stop when it goes by itself
 * @param speed blocks a second
 * @param round after the last stop comes the first place again, not the way back
 * @param then when it has come to a stop
 * @param back when it is at its first place again
 */
public record Mover(
        boolean on,
        String called,
        Optional<String> anchor,
        Optional<V3> from,
        Optional<V3> to,
        Optional<V3> hinge,
        List<Stop> stops,
        Go go,
        Optional<Integer> stop,
        List<V3> calls,
        double rests,
        double speed,
        boolean round,
        Sound sound,
        List<Action> then,
        List<Action> back)
        implements Play {
    /** Blocks along one side at most. */
    public static final int WIDEST = 64;

    /** What moves it. */
    public enum Go {
        /** A player who presses one of its blocks. */
        CALLED("called"),
        /** This action, at once. */
        NOW("now"),
        /** Nobody: it goes from stop to stop all the time. */
        ALWAYS("always");

        final String id;

        Go(String id) {
            this.id = id;
        }

        static final Codec<Go> CODEC = Primitives.enumOf(values(), g -> g.id);
    }

    /** What is heard while it moves. */
    public enum Sound {
        STONE("stone"),
        WOOD("wood"),
        IRON("iron"),
        WATER("water"),
        NONE("none");

        final String id;

        Sound(String id) {
            this.id = id;
        }

        static final Codec<Sound> CODEC = Primitives.enumOf(values(), s -> s.id);
    }

    /**
     * @param move how far from its first place, in blocks
     * @param turn to the right, in whole quarters
     * @param tilt its far side goes up from the hinge, or down when it is less than 0; a quarter at most
     */
    public record Stop(V3 move, int turn, int tilt) {
        static final Codec<Stop> CODEC = StrictCodec.of(RecordCodecBuilder.<Stop>mapCodec(i -> i.group(
                        opt("move", V3.CODEC, V3.ZERO).forGetter(Stop::move),
                        opt("turn", Primitives.intRange(-3, 3), 0).forGetter(Stop::turn),
                        opt("tilt", Primitives.intRange(-1, 1), 0).forGetter(Stop::tilt))
                .apply(i, Stop::new)));
    }

    /** It says what the building is, not only what one of them has to do. */
    public boolean whole() {
        return from.isPresent() && to.isPresent();
    }

    @Override
    public String type() {
        return "mover";
    }

    @Override
    public void look(Seen s) {
        if (!on) return;
        if (from.isPresent() != to.isPresent()) s.error(from.isPresent() ? "to" : "from", "missing", "the other corner");
        if (whole()) {
            V3 a = from.get(), b = to.get();
            double wide = Math.max(Math.abs(a.x() - b.x()), Math.max(Math.abs(a.y() - b.y()), Math.abs(a.z() - b.z())));
            if (wide >= WIDEST) s.error("to", "too_large", "at most " + WIDEST + " blocks along a side");
            if (stops.isEmpty()) s.error("stops", "missing", "it has nowhere to go");
        } else if (called.isEmpty()) s.error("name", "missing", "which building, or its corners");
        if (whole() && stop.filter(n -> n > stops.size()).isPresent()) s.error("stop", "unknown", "there is no such stop");
        s.actions("then", then);
        s.actions("back", back);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "mover",
                RecordCodecBuilder.<Mover>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Mover::on),
                                opt("name", Codec.STRING, "").forGetter(Mover::called),
                                opt("anchor", Primitives.ANCHOR).forGetter(Mover::anchor),
                                opt("from", V3.CODEC).forGetter(Mover::from),
                                opt("to", V3.CODEC).forGetter(Mover::to),
                                opt("hinge", V3.CODEC).forGetter(Mover::hinge),
                                opt("stops", IndexedListCodec.of(Stop.CODEC, 0, 30), List.<Stop>of()).forGetter(Mover::stops),
                                opt("go", Go.CODEC, Go.CALLED).forGetter(Mover::go),
                                opt("stop", Primitives.intRange(0, 30)).forGetter(Mover::stop),
                                opt("calls", IndexedListCodec.of(V3.CODEC, 0, 60), List.<V3>of()).forGetter(Mover::calls),
                                opt("rests", Primitives.doubleRange(0, 3600), 4.0).forGetter(Mover::rests),
                                opt("speed", Primitives.doubleRange(0.1, 40), 3.0).forGetter(Mover::speed),
                                opt("round", Codec.BOOL, false).forGetter(Mover::round),
                                opt("sound", Sound.CODEC, Sound.STONE).forGetter(Mover::sound),
                                opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Mover::then),
                                opt("back", KitCodecs.NESTED, List.<Action>of()).forGetter(Mover::back))
                        .apply(i, Mover::new)));
    }
}
