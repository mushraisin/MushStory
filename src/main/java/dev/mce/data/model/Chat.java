package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Characters talk to each other, and the player only listens (D122).
 *
 * @param id several with different names go on side by side
 * @param path the way they walk, with {@link Moves#WALK}
 * @param hear so far away the last word can be heard; near by all of them
 * @param notice who comes so near is seen, and they fall silent; 0: they do not mind
 * @param trace how words look that are not understood
 * @param pause seconds between two lines
 * @param heard for a player who has understood most of it
 * @param noticed for a player who was seen
 * @param joined for a player who speaks to one of them (D274): they turn to them, and the talk is over
 */
public record Chat(
        boolean on,
        String id,
        List<Line> speech,
        Moves moves,
        List<V3> path,
        Optional<String> anchor,
        double speed,
        double hear,
        double notice,
        Trace trace,
        double pause,
        boolean again,
        List<Action> heard,
        List<Action> noticed,
        List<Action> joined,
        List<Action> then)
        implements Own {

    public enum Moves {
        /** They come together where the first one is. */
        COME("come"),
        WALK("walk"),
        /** Everybody stays where they are. */
        STAY("stay");

        public static final Codec<Moves> CODEC = Primitives.enumOf(values(), h -> h.id);
        public final String id;

        Moves(String id) {
            this.id = id;
        }
    }

    public enum Trace {
        DUST("dust"),
        BARS("bars"),
        WAVE("wave");

        public static final Codec<Trace> CODEC = Primitives.enumOf(values(), l -> l.id);
        public final String id;

        Trace(String id) {
            this.id = id;
        }
    }

    /**
     * @param anim instead of the one that goes with the mood
     * @param item a thing the next one gets into the hand
     * @param quiet heard only half as far
     * @param seconds how long; without it as long as it is read
     * @param does for a player who has understood this line
     */
    public record Line(
            ResourceLocation npc,
            Optional<String> say,
            Enums.Mood mood,
            Optional<ResourceLocation> anim,
            Optional<ResourceLocation> item,
            boolean quiet,
            Optional<Double> seconds,
            List<Action> does) {
        public static final Codec<Line> CODEC = RecordCodecBuilder.create(i -> i.group(
                        req("npc", Primitives.ID).forGetter(Line::npc),
                        opt("say", Codec.STRING).forGetter(Line::say),
                        opt("mood", Enums.Mood.CODEC, Enums.Mood.NEUTRAL).forGetter(Line::mood),
                        opt("anim", Primitives.ID).forGetter(Line::anim),
                        opt("item", Primitives.ID).forGetter(Line::item),
                        opt("quiet", Codec.BOOL, false).forGetter(Line::quiet),
                        opt("seconds", Primitives.doubleRange(0.2, 120)).forGetter(Line::seconds),
                        opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Line::does))
                .apply(i, Line::new));
    }

    public String type() {
        return "chat";
    }

    @Override
    public String name() {
        return id;
    }

    /** Everybody who talks, in the order they begin. */
    public List<ResourceLocation> who() {
        return speech.stream().map(Line::npc).distinct().toList();
    }

    @Override
    public void look(Seen s) {
        if (on && speech.isEmpty()) s.error("speech", "nothing", "nobody says anything");
        if (on && moves == Moves.WALK && path.isEmpty()) s.error("path", "nothing", "there is no way to walk");
        for (int i = 0; i < speech.size(); i++) {
            Line x = speech.get(i);
            String at = "speech[" + i + "].";
            s.npc(at + "npc", x.npc);
            x.say.ifPresent(t -> s.text(at + "say", t));
            x.anim.ifPresent(id -> s.anim(at + "anim", x.npc, id));
            x.item.ifPresent(id -> s.item(at + "item", id));
            s.actions(at + "do", x.does);
        }
        s.actions("heard", heard);
        s.actions("noticed", noticed);
        s.actions("joined", joined);
        s.actions("then", then);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "chat",
                RecordCodecBuilder.<Chat>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Chat::on),
                                opt("id", Primitives.LOCAL, "").forGetter(Chat::id),
                                opt("speech", IndexedListCodec.of(Line.CODEC), List.<Line>of())
                                        .forGetter(Chat::speech),
                                opt("moves", Moves.CODEC, Moves.COME).forGetter(Chat::moves),
                                opt("path", IndexedListCodec.of(V3.CODEC), List.<V3>of())
                                        .forGetter(Chat::path),
                                opt("anchor", Primitives.ANCHOR).forGetter(Chat::anchor),
                                opt("speed", Primitives.doubleRange(0.05, 4), 0.6)
                                        .forGetter(Chat::speed),
                                opt("hear", Primitives.doubleRange(2, 64), 14.0).forGetter(Chat::hear),
                                opt("notice", Primitives.doubleRange(0, 32), 0.0)
                                        .forGetter(Chat::notice),
                                opt("trace", Trace.CODEC, Trace.DUST).forGetter(Chat::trace),
                                opt("pause", Primitives.doubleRange(0, 60), 0.6).forGetter(Chat::pause),
                                opt("again", Codec.BOOL, false).forGetter(Chat::again),
                                opt("heard", KitCodecs.NESTED, List.<Action>of())
                                        .forGetter(Chat::heard),
                                opt("noticed", KitCodecs.NESTED, List.<Action>of())
                                        .forGetter(Chat::noticed),
                                opt("joined", KitCodecs.NESTED, List.<Action>of())
                                        .forGetter(Chat::joined),
                                opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Chat::then))
                        .apply(i, Chat::new)));
    }
}
