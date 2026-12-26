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

/** What happens only while nobody looks (D112). */
public sealed interface Unwatched extends Own {
    enum Does {
        /** Only the actions run. */
        NOTHING("nothing"),
        SHUT("shut"),
        OPEN("open"),
        /** A block goes to another place. */
        MOVE("move"),
        /** A block turns to the player. */
        TURN("turn"),
        /** A block becomes another one. */
        SWAP("swap");

        public static final Codec<Does> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Does(String id) {
            this.id = id;
        }
    }

    /**
     * Something changes as soon as nobody looks there.
     *
     * @param pos the block; without a place and an anchor a door is the nearest one behind the player
     * @param to where the block goes, counted from where it is; without it one block towards the player
     * @param block what it becomes
     * @param near the player has to be so near
     * @param delay seconds before it begins, and between two times
     * @param times 0: until the story ends it
     * @param sound instead of the usual one
     */
    record Unseen(
            boolean on,
            String name,
            Does does,
            Optional<V3> pos,
            Optional<String> anchor,
            Optional<V3> to,
            Optional<ResourceLocation> block,
            double near,
            double delay,
            int times,
            Optional<ResourceLocation> sound,
            List<Action> then)
            implements Unwatched {
        public String type() {
            return "unseen";
        }

        @Override
        public void look(Seen s) {
            block.ifPresent(b -> s.item("block", b));
            s.actions("then", then);
        }
    }

    /**
     * A character stands like a statue while somebody looks and comes nearer while nobody does.
     *
     * @param material a block it is made of; without it the character looks as usual
     * @param poses animations, their middle is held; the first far away, the last beside the player
     * @param blinks every so many seconds the player blinks, 0: never
     * @param dark what stands in the dark is not seen
     * @param caught when it has got the player
     */
    record Statue(
            boolean on,
            ResourceLocation npc,
            Optional<V3> pos,
            Optional<String> anchor,
            Optional<ResourceLocation> material,
            List<ResourceLocation> poses,
            double speed,
            double blinks,
            boolean dark,
            double seconds,
            List<Action> caught,
            List<Action> then)
            implements Unwatched {
        private static final List<ResourceLocation> USUAL =
                List.of("statue_stand", "statue_cover", "statue_point", "statue_reach").stream()
                        .map(p -> ResourceLocation.fromNamespaceAndPath("mce", p))
                        .toList();

        public List<ResourceLocation> held() {
            return poses.isEmpty() ? USUAL : poses;
        }

        public String type() {
            return "statue";
        }

        @Override
        public String name() {
            return npc.toString();
        }

        @Override
        public void look(Seen s) {
            s.npc("npc", npc);
            material.ifPresent(m -> s.item("material", m));
            for (ResourceLocation p : poses) s.anim("poses", npc, p);
            s.actions("caught", caught);
            s.actions("then", then);
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "unseen",
                        RecordCodecBuilder.<Unseen>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Unseen::on),
                                        opt("name", Codec.STRING, "").forGetter(Unseen::name),
                                        opt("does", Does.CODEC, Does.NOTHING).forGetter(Unseen::does),
                                        opt("pos", V3.CODEC).forGetter(Unseen::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Unseen::anchor),
                                        opt("to", V3.CODEC).forGetter(Unseen::to),
                                        opt("block", Primitives.ID).forGetter(Unseen::block),
                                        opt("near", Primitives.doubleRange(1, 64), 16.0)
                                                .forGetter(Unseen::near),
                                        opt("delay", Primitives.doubleRange(0, 3600), 0.0)
                                                .forGetter(Unseen::delay),
                                        opt("times", Codec.intRange(0, 1000), 1).forGetter(Unseen::times),
                                        opt("sound", Primitives.ID).forGetter(Unseen::sound),
                                        opt("then", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Unseen::then))
                                .apply(i, Unseen::new)))
                .add(
                        "statue",
                        RecordCodecBuilder.<Statue>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Statue::on),
                                        req("npc", Primitives.ID).forGetter(Statue::npc),
                                        opt("pos", V3.CODEC).forGetter(Statue::pos),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Statue::anchor),
                                        opt("material", Primitives.ID).forGetter(Statue::material),
                                        opt(
                                                        "poses",
                                                        IndexedListCodec.of(Primitives.ID, 0, 16),
                                                        List.<ResourceLocation>of())
                                                .forGetter(Statue::poses),
                                        opt("speed", Primitives.doubleRange(0.2, 6), 1.0)
                                                .forGetter(Statue::speed),
                                        opt("blinks", Primitives.doubleRange(0, 120), 0.0)
                                                .forGetter(Statue::blinks),
                                        opt("dark", Codec.BOOL, true).forGetter(Statue::dark),
                                        opt("seconds", Primitives.doubleRange(0, 3600), 0.0)
                                                .forGetter(Statue::seconds),
                                        opt("caught", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Statue::caught),
                                        opt("then", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Statue::then))
                                .apply(i, Statue::new)));
    }
}
