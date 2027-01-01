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
 * A character does something in the world, one step after another (D118).
 *
 * @param anchor what the places are counted from
 * @param again from the first step again after the last one
 * @param then after the last step; one who sits, lies or works there stays all the same
 */
public record Errand(
        boolean on,
        ResourceLocation npc,
        Optional<String> anchor,
        List<Step> steps,
        double speed,
        boolean again,
        List<Action> then)
        implements Own {

    public enum How {
        /** By the block: a chair is sat on, a chest opened. */
        AUTO("auto"),
        GO("go"),
        /** Goes up to the player. */
        PLAYER("player"),
        SIT("sit"),
        LIE("lie"),
        OPEN("open"),
        LIGHT("light"),
        OUT("out"),
        USE("use"),
        WORK("work"),
        TAKE("take"),
        PUT("put"),
        LOOK("look"),
        /** Goes up to the player and hands over what is in the hand, or {@code item}. */
        GIVE("give"),
        /** With the back, a shoulder or the hands on it. */
        LEAN("lean");

        public static final Codec<How> CODEC = Primitives.enumOf(values(), h -> h.id);
        public final String id;

        How(String id) {
            this.id = id;
        }

        /** Goes on until something else begins. */
        public boolean lasts() {
            return this == SIT || this == LIE || this == WORK || this == LEAN;
        }

        /** So many seconds, unless something else is said. */
        public double usual(boolean anim) {
            return switch (this) {
                case SIT, WORK -> 8;
                case LIE -> 20;
                case OPEN -> 2.5;
                case LOOK -> 3;
                default -> anim ? 3 : 0.3;
            };
        }
    }

    /**
     * @param pos the block; without it where they are
     * @param item what they have in the hand for it, take or put down
     * @param anim instead of the usual one
     * @param turn where they look, in degrees from the direction of the anchor
     * @param seconds how long; without it as long as is usual, in the last step until something else begins
     * @param say what they say there
     * @param does when it is done
     */
    public record Step(
            How how,
            Optional<V3> pos,
            Optional<ResourceLocation> item,
            Optional<ResourceLocation> anim,
            Optional<Double> turn,
            Optional<Double> seconds,
            Optional<String> say,
            List<Action> does) {
        public static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
                        opt("how", How.CODEC, How.AUTO).forGetter(Step::how),
                        opt("pos", V3.CODEC).forGetter(Step::pos),
                        opt("item", Primitives.ID).forGetter(Step::item),
                        opt("anim", Primitives.ID).forGetter(Step::anim),
                        opt("turn", Primitives.doubleRange(-360, 360)).forGetter(Step::turn),
                        opt("seconds", Primitives.doubleRange(0, 3600)).forGetter(Step::seconds),
                        opt("say", Codec.STRING).forGetter(Step::say),
                        opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Step::does))
                .apply(i, Step::new));
    }

    public String type() {
        return "errand";
    }

    @Override
    public String name() {
        return npc.toString();
    }

    @Override
    public void look(Seen s) {
        s.npc("npc", npc);
        if (on && steps.isEmpty()) s.error("steps", "nothing", "there is nothing to do");
        for (int i = 0; i < steps.size(); i++) {
            Step x = steps.get(i);
            String at = "steps[" + i + "].";
            x.item.ifPresent(id -> s.item(at + "item", id));
            x.anim.ifPresent(id -> s.anim(at + "anim", npc, id));
            x.say.ifPresent(t -> s.text(at + "say", t));
            s.actions(at + "do", x.does);
        }
        s.actions("then", then);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                "errand",
                RecordCodecBuilder.<Errand>mapCodec(i -> i.group(
                                opt("on", Codec.BOOL, true).forGetter(Errand::on),
                                req("npc", Primitives.ID).forGetter(Errand::npc),
                                opt("anchor", Primitives.ANCHOR).forGetter(Errand::anchor),
                                opt("steps", IndexedListCodec.of(Step.CODEC), List.<Step>of())
                                        .forGetter(Errand::steps),
                                opt("speed", Primitives.doubleRange(0.05, 4), 0.8)
                                        .forGetter(Errand::speed),
                                opt("again", Codec.BOOL, false).forGetter(Errand::again),
                                opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Errand::then))
                        .apply(i, Errand::new)));
    }
}
