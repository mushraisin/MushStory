package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * How large words are shown (D107).
 *
 * @param wall what the wall is made of
 * @param letters what the letters are made of
 */
public record TitleLook(As as, Optional<ResourceLocation> wall, Optional<ResourceLocation> letters) {
    public enum As {
        /** Letters of metal in the dark, a light goes past behind them. */
        LIGHT("light"),
        /** Over the picture. */
        BAND("band"),
        /** Letters stand out from a wall in the dark. */
        WALL("wall"),
        /** Letters are cut into it. */
        CARVED("carved"),
        /** Letters of blocks stand in the world before the player. */
        WORLD("world");

        public final String id;

        As(String id) {
            this.id = id;
        }

        public static final Codec<As> CODEC = Primitives.enumOf(values(), a -> a.id);
    }

    /** For names of chapters and endings when the author says nothing. */
    public static final TitleLook USUAL = new TitleLook(As.LIGHT, Optional.empty(), Optional.empty());

    public static final TitleLook BAND = new TitleLook(As.BAND, Optional.empty(), Optional.empty());

    public static final Codec<TitleLook> CODEC = StrictCodec.of(RecordCodecBuilder.<TitleLook>mapCodec(i -> i.group(
                    opt("as", As.CODEC, As.LIGHT).forGetter(TitleLook::as),
                    opt("wall", Primitives.ID).forGetter(TitleLook::wall),
                    opt("letters", Primitives.ID).forGetter(TitleLook::letters))
            .apply(i, TitleLook::new)));
}
