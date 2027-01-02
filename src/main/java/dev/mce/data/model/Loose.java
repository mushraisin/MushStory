package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Blocks that come loose and are one heavy thing from then on (D289): it falls, swings, turns, floats, and players drag it.
 * For this the mod Sable has to be there; without it the blocks stay where they are and the story goes on.
 *
 * @param from a corner of the blocks, {@code to} the opposite one; without that one only this block
 * @param block it is built of these blocks where nothing stands; else of what is there
 * @param hook where its rope or its hinge is; without it above its middle, or at its edge
 * @param push it gets a blow towards this place when it comes loose
 * @param speed blocks a second of that blow
 * @param drag players take hold of it with an empty hand
 * @param harm half hearts for whoever it hits with full force
 * @param goal when it is there, {@code then} comes; without it when it has come to rest
 * @param back when it is ended, its blocks stand where they stood; else it is gone
 */
public record Loose(
        boolean off,
        String called,
        V3 from,
        Optional<V3> to,
        Optional<String> anchor,
        Optional<ResourceLocation> block,
        Holds holds,
        Optional<V3> hook,
        Optional<V3> push,
        double speed,
        boolean drag,
        double harm,
        Optional<V3> goal,
        boolean back,
        double lasts,
        List<Action> then)
        implements Power {
    /** Blocks along one side at most. */
    public static final int WIDEST = 24;

    /** What keeps it. */
    public enum Holds {
        FALLS("falls"),
        ROPE("rope"),
        /** It turns around an upright line, as a door does. */
        DOOR("door"),
        /** It turns around a level line across its narrow side, as a wheel or a seesaw does. */
        WHEEL("wheel"),
        FLOATS("floats");

        public static final Codec<Holds> CODEC = Primitives.enumOf(values(), h -> h.id);
        public final String id;

        Holds(String id) {
            this.id = id;
        }

        public boolean hangs() {
            return this == ROPE || this == DOOR || this == WHEEL;
        }
    }

    @Override
    public String type() {
        return "loose";
    }

    @Override
    public V3 at() {
        return from;
    }

    @Override
    public double seconds() {
        return 0;
    }

    @Override
    public double reach() {
        return WIDEST;
    }

    @Override
    public boolean own() {
        return true;
    }

    /** The story goes on only when it is there or lies still. */
    public boolean awaited() {
        return goal.isPresent() || holds == Holds.FALLS;
    }

    /** Its corners, its hook, where it is pushed to, its goal: always five. */
    public List<V3> points() {
        return List.of(from, to.orElse(from), hook.orElse(from), push.orElse(from), goal.orElse(from));
    }

    @Override
    public void look(Seen s) {
        if (!off && to.isPresent()) {
            V3 t = to.get();
            double most = Math.max(Math.abs(t.x() - from.x()), Math.max(Math.abs(t.y() - from.y()), Math.abs(t.z() - from.z())));
            if (most >= WIDEST) s.error("to", "loose_large", "at most " + WIDEST + " blocks along one side");
        }
        block.ifPresent(b -> s.item("block", b));
        s.actions("then", then);
    }

    static final MapCodec<Loose> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("off", Codec.BOOL, false).forGetter(Loose::off),
                    opt("name", Codec.STRING, "").forGetter(Loose::called),
                    opt("from", V3.CODEC, V3.ZERO).forGetter(Loose::from),
                    opt("to", V3.CODEC).forGetter(Loose::to),
                    opt("anchor", Primitives.ANCHOR).forGetter(Loose::anchor),
                    opt("block", Primitives.ID).forGetter(Loose::block),
                    opt("holds", Holds.CODEC, Holds.FALLS).forGetter(Loose::holds),
                    opt("hook", V3.CODEC).forGetter(Loose::hook),
                    opt("push", V3.CODEC).forGetter(Loose::push),
                    opt("speed", Primitives.doubleRange(0.5, 40), 5.0).forGetter(Loose::speed),
                    opt("drag", Codec.BOOL, true).forGetter(Loose::drag),
                    opt("harm", Primitives.doubleRange(0, 40), 0.0).forGetter(Loose::harm),
                    opt("goal", V3.CODEC).forGetter(Loose::goal),
                    opt("back", Codec.BOOL, true).forGetter(Loose::back),
                    opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Loose::lasts),
                    opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Loose::then))
            .apply(i, Loose::new));
}
