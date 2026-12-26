package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.StrictCodec;

/** What moves in the face of a player (D156). Where it is on the skin is found by itself: every player has another. */
public record Mien(boolean eyes, boolean brows, boolean mouth) {
    public static final Mien ALL = new Mien(true, true, true), NONE = new Mien(false, false, false);

    public static final Codec<Mien> CODEC = StrictCodec.of(RecordCodecBuilder.<Mien>mapCodec(i -> i.group(
                    opt("eyes", Codec.BOOL, true).forGetter(Mien::eyes),
                    opt("brows", Codec.BOOL, true).forGetter(Mien::brows),
                    opt("mouth", Codec.BOOL, true).forGetter(Mien::mouth))
            .apply(i, Mien::new)));

    /** What both allow. */
    public Mien and(Mien o) {
        return new Mien(eyes && o.eyes, brows && o.brows, mouth && o.mouth);
    }
}
