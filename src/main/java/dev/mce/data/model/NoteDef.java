package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;

/** Something to read: a letter, a page of a diary, a sign (DATA_FORMAT §9a). It stays in the journal. */
public record NoteDef(String title, List<String> pages, Optional<String> from, Look look) {

    /** What it is written on. */
    public enum Look {
        PAPER("paper"),
        STONE("stone"),
        SCREEN("screen");

        public final String id;

        Look(String id) {
            this.id = id;
        }

        public static final Codec<Look> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public static final Codec<NoteDef> CODEC = StrictCodec.of(RecordCodecBuilder.<NoteDef>mapCodec(i -> i.group(
                    req("title", Primitives.TEXT_KEY).forGetter(NoteDef::title),
                    req("pages", IndexedListCodec.of(Primitives.TEXT_KEY, 1, 64))
                            .forGetter(NoteDef::pages),
                    opt("from", Primitives.TEXT_KEY).forGetter(NoteDef::from),
                    opt("look", Look.CODEC, Look.PAPER).forGetter(NoteDef::look))
            .apply(i, NoteDef::new)));
}
