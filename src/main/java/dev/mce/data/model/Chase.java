package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * The player runs along a way and something comes behind (D80). Whoever is caught begins again from the start of
 * the way, with the world as it was.
 *
 * @param speed blocks in a second; a player who runs makes 5.6
 * @param grace how long it waits before it starts
 * @param width how far to each side of the way it reaches
 * @param npc a character who runs in front of it
 */
public record Chase(
        Kind kind,
        List<V3> path,
        Optional<String> anchor,
        double speed,
        int grace,
        double width,
        Optional<ResourceLocation> npc,
        List<Action> then,
        List<Action> caught) {
    public enum Kind {
        /** The ground falls down. */
        COLLAPSE("collapse"),
        /** The ground burns. */
        FIRE("fire"),
        /** A dark cloud; the world stays whole. */
        DARK("dark"),
        /** Nothing of its own: only the character. */
        NOBODY("nothing");

        public final String id;

        Kind(String id) {
            this.id = id;
        }

        public static final Codec<Kind> CODEC = Primitives.enumOf(values(), k -> k.id);
    }

    static final MapCodec<Chase> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("kind", Kind.CODEC, Kind.COLLAPSE).forGetter(Chase::kind),
                    req("path", IndexedListCodec.of(V3.CODEC, 2, 256)).forGetter(Chase::path),
                    opt("anchor", Primitives.ANCHOR).forGetter(Chase::anchor),
                    opt("speed", Primitives.doubleRange(0.5, 30), 4.4).forGetter(Chase::speed),
                    opt("grace", Primitives.TICKS, 40).forGetter(Chase::grace),
                    opt("width", Primitives.doubleRange(0.5, 12), 3.0).forGetter(Chase::width),
                    opt("npc", Primitives.ID).forGetter(Chase::npc),
                    opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Chase::then),
                    opt("caught", KitCodecs.NESTED, List.<Action>of()).forGetter(Chase::caught))
            .apply(i, Chase::new));
}
