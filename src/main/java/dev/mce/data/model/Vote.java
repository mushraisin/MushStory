package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;

/**
 * An important choice belongs to everybody who is there (D204): the answer with most voices happens. Alone it is a
 * choice as any other.
 *
 * @param time ticks the others have after the first voice
 * @param tie which of the answers with as many voices happens
 * @param reach blocks around the one who is asked; everybody there has a voice
 */
public record Vote(int time, Tie tie, double reach) {
    public enum Tie {
        RANDOM("random"),
        /** What was said first. */
        FIRST("first"),
        /** What the one says who was asked. */
        ASKED("asked");

        public final String id;

        Tie(String id) {
            this.id = id;
        }

        public static final Codec<Tie> CODEC = Primitives.enumOf(values(), t -> t.id);
    }

    public static final Codec<Vote> CODEC = StrictCodec.of(RecordCodecBuilder.<Vote>mapCodec(i -> i.group(
                    opt("time", Primitives.intRange(20, 72000), 400).forGetter(Vote::time),
                    opt("tie", Tie.CODEC, Tie.RANDOM).forGetter(Vote::tie),
                    opt("reach", Codec.doubleRange(1, 256), 48.0).forGetter(Vote::reach))
            .apply(i, Vote::new)));
}
