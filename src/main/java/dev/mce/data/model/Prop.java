package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A thing a scene can move (D35, DATA_FORMAT §7.8): an item, a block, an entity without a mind of its
 * own, or a piece of the world taken from its place for the time of the scene.
 *
 * @param data what makes this one special, as the game writes it: components of an item, data of a block
 *     or of an entity
 * @param light it shines (D76); with nothing else said it is only light, a lamp nobody sees
 * @param pivot what it turns around, from its origin: forward, up, right
 * @param breaks how a piece of the world goes when the keys take it {@code apart}
 * @param solid in a live scene the piece really leaves its place, and players stand on it and go with it (D276)
 * @param after where its blocks are when that scene is over
 * @param target in a live scene players can strike it until it breaks (D278)
 */
public record Prop(
        String id,
        Optional<ResourceLocation> item,
        Optional<String> block,
        Optional<ResourceLocation> entity,
        Optional<Region> blocks,
        Optional<String> data,
        Optional<V3> pivot,
        Optional<Lamp> light,
        Breaks breaks,
        boolean solid,
        After after,
        Optional<Mark> target) {
    /**
     * What can be struck is a ball around the point it turns around.
     *
     * @param hits how many blows it bears, by all players together
     * @param wide how far it reaches from its middle
     */
    public record Mark(int hits, double wide) {
        static final Codec<Mark> CODEC = StrictCodec.of(RecordCodecBuilder.<Mark>mapCodec(i -> i.group(
                        opt("hits", Primitives.intRange(1, 10000), 3).forGetter(Mark::hits),
                        opt("wide", Primitives.doubleRange(0.1, 64), 0.8).forGetter(Mark::wide))
                .apply(i, Mark::new)));
    }

    /** Letters of {@link #data} at most: a scene is sent to every player. */
    public static final int MOST_DATA = 16000;

    /** The way a piece of the world comes apart when its keys say so (D186). */
    public enum Breaks {
        /** Lump by lump it rises into the air and is gone there. */
        UP("up"),
        /** It comes down where it stood. */
        FALL("fall"),
        /** It is thrown away from its middle. */
        BLAST("blast");

        public final String id;

        Breaks(String id) {
            this.id = id;
        }

        public static final Codec<Breaks> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What becomes of a solid piece of the world. */
    public enum After {
        /** It is where it was before. */
        BACK("back"),
        /** It stays where the scene has brought it, turned by whole quarters. */
        LANDS("lands"),
        /** It is no more. */
        GONE("gone");

        public final String id;

        After(String id) {
            this.id = id;
        }

        public static final Codec<After> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** Places in a piece of the world at most, air among them. */
    public static final int MOST_BLOCKS = 64000;

    /** Two corners in scene space, both included. */
    public record Region(V3 from, V3 to) {
        public static final Codec<Region> CODEC = StrictCodec.of(RecordCodecBuilder.<Region>mapCodec(i -> i.group(
                        req("from", V3.CODEC).forGetter(Region::from),
                        req("to", V3.CODEC).forGetter(Region::to))
                .apply(i, Region::new)));

        /** The middle of its floor. */
        public V3 origin() {
            return new V3((from.x() + to.x()) / 2, Math.min(from.y(), to.y()), (from.z() + to.z()) / 2);
        }

        public double height() {
            return Math.abs(to.y() - from.y()) + 1;
        }
    }

    public static final Codec<Prop> CODEC = StrictCodec.of(RecordCodecBuilder.<Prop>mapCodec(i -> i.group(
                    req("id", Primitives.LOCAL).forGetter(Prop::id),
                    opt("item", Primitives.ID).forGetter(Prop::item),
                    opt("block", Codec.STRING).forGetter(Prop::block),
                    opt("entity", Primitives.ID).forGetter(Prop::entity),
                    opt("blocks", Region.CODEC).forGetter(Prop::blocks),
                    opt("data", Codec.STRING).forGetter(Prop::data),
                    opt("pivot", V3.CODEC).forGetter(Prop::pivot),
                    opt("light", Lamp.CODEC).forGetter(Prop::light),
                    opt("breaks", Breaks.CODEC, Breaks.UP).forGetter(Prop::breaks),
                    opt("solid", Codec.BOOL, false).forGetter(Prop::solid),
                    opt("after", After.CODEC, After.BACK).forGetter(Prop::after),
                    opt("target", Mark.CODEC).forGetter(Prop::target))
            .apply(i, Prop::new)));

    /** How many of the four ways to say what it is are used; one is right. */
    public int looks() {
        return (item.isPresent() ? 1 : 0)
                + (block.isPresent() ? 1 : 0)
                + (entity.isPresent() ? 1 : 0)
                + (blocks.isPresent() ? 1 : 0);
    }

    /** Blocks turn around their middle, items and entities around their origin. */
    public V3 turnsAround() {
        return pivot.orElseGet(() -> block.isPresent()
                ? new V3(0, 0.5, 0)
                : blocks.map(b -> new V3(0, b.height() / 2, 0)).orElse(V3.ZERO));
    }
}
