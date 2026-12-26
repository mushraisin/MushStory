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

/** Somebody looks for the player, and the player hides (D110). */
public sealed interface Hunted extends Own {
    /**
     * A character looks for the player: goes round, listens, follows, looks into places to hide.
     *
     * @param path where they go while there is nothing to follow; without it anywhere around
     * @param anchor where the path is counted from
     * @param sees how far they see
     * @param hears how far they hear steps; running is heard twice as far
     * @param speed 1 is a walk; they run after somebody they see
     * @param looks whether they look into places to hide
     * @param seconds how long it lasts, 0: until the story ends it
     * @param caught when they have got the player
     * @param then when the time is over
     */
    record Hunt(
            boolean on,
            ResourceLocation npc,
            List<V3> path,
            Optional<String> anchor,
            double sees,
            double hears,
            double speed,
            boolean looks,
            double seconds,
            List<Action> caught,
            List<Action> then)
            implements Hunted {
        public String type() {
            return "hunt";
        }

        @Override
        public String name() {
            return npc.toString();
        }

        @Override
        public void look(Seen s) {
            s.npc("npc", npc);
            s.actions("caught", caught);
            s.actions("then", then);
        }
    }

    /**
     * Where the player can hide besides wardrobes and beds.
     *
     * @param blocks ids or #tags
     * @param breath how many seconds they can hold it
     */
    record Hide(boolean on, List<String> blocks, double breath) implements Hunted {
        public static final Hide USUAL = new Hide(true, List.of(), 8);

        public String type() {
            return "hide";
        }

        @Override
        public boolean stays() {
            return true;
        }
    }

    /**
     * Something makes a noise, and whoever looks for the player goes there.
     *
     * @param loud how far it is heard
     */
    record Noise(Optional<V3> pos, Optional<String> anchor, double loud, Optional<ResourceLocation> sound)
            implements Hunted {
        public String type() {
            return "noise";
        }

        @Override
        public void look(Seen s) {}
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "hunt",
                        RecordCodecBuilder.<Hunt>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Hunt::on),
                                        req("npc", Primitives.ID).forGetter(Hunt::npc),
                                        opt("path", IndexedListCodec.of(V3.CODEC, 0, 64), List.<V3>of())
                                                .forGetter(Hunt::path),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Hunt::anchor),
                                        opt("sees", Primitives.doubleRange(0, 64), 14.0)
                                                .forGetter(Hunt::sees),
                                        opt("hears", Primitives.doubleRange(0, 64), 8.0)
                                                .forGetter(Hunt::hears),
                                        opt("speed", Primitives.doubleRange(0.2, 4), 1.0)
                                                .forGetter(Hunt::speed),
                                        opt("looks", Codec.BOOL, true).forGetter(Hunt::looks),
                                        opt("seconds", Primitives.doubleRange(0, 3600), 0.0)
                                                .forGetter(Hunt::seconds),
                                        opt("caught", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Hunt::caught),
                                        opt("then", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Hunt::then))
                                .apply(i, Hunt::new)))
                .add(
                        "hide",
                        RecordCodecBuilder.<Hide>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Hide::on),
                                        opt("blocks", IndexedListCodec.of(Codec.STRING, 0, 64), List.<String>of())
                                                .forGetter(Hide::blocks),
                                        opt("breath", Primitives.doubleRange(1, 120), 8.0)
                                                .forGetter(Hide::breath))
                                .apply(i, Hide::new)))
                .add(
                        "noise",
                        RecordCodecBuilder.<Noise>mapCodec(i -> i.group(
                                        opt("pos", V3.CODEC).forGetter(Noise::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Noise::anchor),
                                        opt("loud", Primitives.doubleRange(1, 64), 12.0)
                                                .forGetter(Noise::loud),
                                        opt("sound", Primitives.ID).forGetter(Noise::sound))
                                .apply(i, Noise::new)));
    }
}
