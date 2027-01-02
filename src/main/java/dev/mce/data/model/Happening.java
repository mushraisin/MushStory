package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Something large happens in the world for everybody who is there (D277): a clock runs down to it, then it goes from stage
 * to stage, and all players bring each of them forward together.
 *
 * @param called several with different names go on side by side
 * @param title what it is called on the screen, a text key
 * @param at where it is; without it where the first player stands
 * @param anchor where the place is counted from
 * @param reach who is as near as that takes part
 * @param joins whoever comes near later is in it as well
 * @param start so many seconds until it begins
 * @param clock how the time until then is shown in the world
 * @param then when the last stage is over
 * @param lost when a stage that has to be done in time was not
 */
public record Happening(
        boolean on,
        String called,
        Optional<String> title,
        Optional<V3> at,
        Optional<String> anchor,
        int reach,
        boolean joins,
        int start,
        Optional<Clock> clock,
        List<Stage> stages,
        List<Action> then,
        List<Action> lost)
        implements Own {
    /**
     * Large digits of blocks over the place.
     *
     * @param block what they are made of
     * @param high how high they are, in blocks
     * @param up how high over the place they hang
     */
    public record Clock(ResourceLocation block, double high, double up) {}

    /** What comes when the time of a stage is over and not all of it is done. */
    public enum Late {
        ON("on"),
        AGAIN("again"),
        LOST("lost");

        final String id;

        Late(String id) {
            this.id = id;
        }

        static final Codec<Late> CODEC = Primitives.enumOf(values(), l -> l.id);
    }

    /**
     * It is over when all of it is done, or its time is; with neither of them when its scene is.
     *
     * @param text what the players have to do, a text key
     * @param scene plays while it goes on
     * @param loops the scene begins again until the stage is over
     * @param seconds how long there is time; 0 is without an end
     * @param goal what all players do together
     * @param each what the story does for every player when it begins
     * @param once what it does only once
     */
    public record Stage(
            Optional<String> text,
            Optional<ResourceLocation> scene,
            boolean loops,
            int seconds,
            Optional<Goal> goal,
            Late late,
            List<Action> each,
            List<Action> once) {}

    /**
     * @param of only this, as in {@link Deed}; the name of a signal or of a thing of a scene
     * @param count how much of it, by all players together
     * @param grows so much for one player; more when there are more of them
     */
    public record Goal(Deed.Does does, Optional<String> of, int count, boolean grows) {}

    @Override
    public String type() {
        return "happening";
    }

    @Override
    public String name() {
        return called;
    }

    @Override
    public boolean endsAll() {
        return !on && called.isEmpty();
    }

    @Override
    public void look(Seen s) {
        title.ifPresent(t -> s.text("title", t));
        if (on && stages.isEmpty()) s.error("stages", "missing", "at least one stage");
        for (int i = 0; i < stages.size(); i++) {
            Stage x = stages.get(i);
            String at = "stages[" + i + "].";
            x.text().ifPresent(t -> s.text(at + "text", t));
            x.scene().ifPresent(id -> s.scene(at + "scene", id));
            if (x.goal().isPresent() && x.goal().get().does() == Deed.Does.SIGNAL && x.goal().get().of().isEmpty()) s.error(at + "goal", "missing", "the name it waits for");
            s.actions(at + "do", x.each());
            s.actions(at + "once", x.once());
        }
        s.actions("then", then);
        s.actions("lost", lost);
    }

    private static final Codec<Clock> CLOCK = RecordCodecBuilder.create(i -> i.group(
                    opt("block", Primitives.ID, ResourceLocation.withDefaultNamespace("shroomlight")).forGetter(Clock::block),
                    opt("high", Primitives.doubleRange(1, 64), 5.0).forGetter(Clock::high),
                    opt("up", Primitives.doubleRange(0, 200), 6.0).forGetter(Clock::up))
            .apply(i, Clock::new));

    private static final Codec<Goal> GOAL = RecordCodecBuilder.create(i -> i.group(
                    opt("does", Deed.Does.CODEC, Deed.Does.KILL).forGetter(Goal::does),
                    opt("of", Codec.STRING).forGetter(Goal::of),
                    opt("count", Primitives.intRange(1, 100000), 10).forGetter(Goal::count),
                    opt("grows", Codec.BOOL, true).forGetter(Goal::grows))
            .apply(i, Goal::new));

    private static final Codec<Stage> STAGE = RecordCodecBuilder.create(i -> i.group(
                    opt("text", Primitives.TEXT_KEY).forGetter(Stage::text),
                    opt("scene", Primitives.ID).forGetter(Stage::scene),
                    opt("loops", Codec.BOOL, true).forGetter(Stage::loops),
                    opt("seconds", Primitives.intRange(0, 7200), 0).forGetter(Stage::seconds),
                    opt("goal", GOAL).forGetter(Stage::goal),
                    opt("late", Late.CODEC, Late.ON).forGetter(Stage::late),
                    opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Stage::each),
                    opt("once", KitCodecs.NESTED, List.<Action>of()).forGetter(Stage::once))
            .apply(i, Stage::new));

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "happening",
                RecordCodecBuilder.<Happening>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Happening::on),
                                opt("name", Codec.STRING, "").forGetter(Happening::called),
                                opt("title", Primitives.TEXT_KEY).forGetter(Happening::title),
                                opt("at", V3.CODEC).forGetter(Happening::at),
                                opt("anchor", Primitives.ANCHOR).forGetter(Happening::anchor),
                                opt("reach", Primitives.intRange(8, 1000), 80).forGetter(Happening::reach),
                                opt("joins", Codec.BOOL, true).forGetter(Happening::joins),
                                opt("start", Primitives.intRange(0, 86400), 0).forGetter(Happening::start),
                                opt("clock", CLOCK).forGetter(Happening::clock),
                                opt("stages", IndexedListCodec.of(STAGE, 0, 30), List.<Stage>of()).forGetter(Happening::stages),
                                opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Happening::then),
                                opt("lost", KitCodecs.NESTED, List.<Action>of()).forGetter(Happening::lost))
                        .apply(i, Happening::new)));
    }
}
