package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Something heavy that several players move together (D283): each takes a wheel, a lever or a rope and holds on. It goes
 * only while enough of them do.
 *
 * @param points where the handles are
 * @param turn where the handles look, as a character that stands there
 * @param look how a handle is built, as {@link Gun#look}; {@code none} for blocks that are there already
 * @param text what is done, over the bar
 * @param need so many have to hold on at once
 * @param strict it stays so when fewer players are there; else all who are there are enough
 * @param holds seconds it takes
 * @param falls it goes back when they let go
 * @param lasts so long it can be tried; 0 always
 * @param lost when that time is over and it is not done
 * @param npc a character who takes a free handle and helps
 * @param mover a {@link Mover} with this name goes to its next stop as far as they have come
 */
public record Effort(
        boolean off,
        String called,
        List<V3> points,
        Optional<String> anchor,
        double turn,
        String look,
        Optional<String> text,
        int need,
        boolean strict,
        double holds,
        boolean falls,
        double lasts,
        List<Action> lost,
        Optional<ResourceLocation> npc,
        String mover,
        List<Action> then)
        implements Power {
    public static final String NONE = "none";
    /** So far from a handle a player still holds it. */
    public static final double NEAR = 2.2;

    @Override
    public String type() {
        return "effort";
    }

    @Override
    public V3 at() {
        return points.isEmpty() ? V3.ZERO : points.getFirst();
    }

    @Override
    public double seconds() {
        return 0;
    }

    @Override
    public double reach() {
        return points.stream().mapToDouble(p -> Math.sqrt(Math.pow(p.x() - at().x(), 2) + Math.pow(p.y() - at().y(), 2) + Math.pow(p.z() - at().z(), 2))).max().orElse(0);
    }

    @Override
    public boolean own() {
        return true; // for all who have helped
    }

    @Override
    public void look(Seen s) {
        if (!off && points.isEmpty()) s.error("points", "effort_nowhere", "at least one handle");
        if (!off && need > points.size() && !points.isEmpty()) s.error("need", "effort_many", "more players are needed than there are handles");
        npc.ifPresent(n -> s.npc("npc", n));
        if (!off && npc.isPresent() && points.size() == 1) s.error("npc", "effort_full", "there is no handle left for them");
        s.actions("lost", lost);
        s.actions("then", then);
    }

    static final MapCodec<Effort> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("off", Codec.BOOL, false).forGetter(Effort::off),
                    opt("name", Codec.STRING, "").forGetter(Effort::called),
                    opt("points", IndexedListCodec.of(V3.CODEC, 0, 16), List.<V3>of()).forGetter(Effort::points),
                    opt("anchor", Primitives.ANCHOR).forGetter(Effort::anchor),
                    opt("turn", Primitives.doubleRange(-360, 360), 0.0).forGetter(Effort::turn),
                    opt("look", Gun.LOOK, "wheel").forGetter(Effort::look),
                    opt("text", Primitives.TEXT_KEY).forGetter(Effort::text),
                    opt("need", Codec.intRange(1, 16), 1).forGetter(Effort::need),
                    opt("strict", Codec.BOOL, false).forGetter(Effort::strict),
                    opt("holds", Primitives.doubleRange(0.5, 600), 8.0).forGetter(Effort::holds),
                    opt("falls", Codec.BOOL, true).forGetter(Effort::falls),
                    opt("lasts", Primitives.doubleRange(0, 3600), 0.0).forGetter(Effort::lasts),
                    opt("lost", KitCodecs.NESTED, List.<Action>of()).forGetter(Effort::lost),
                    opt("npc", Primitives.ID).forGetter(Effort::npc),
                    opt("mover", Codec.STRING, "").forGetter(Effort::mover),
                    opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Effort::then))
            .apply(i, Effort::new));
}
