package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;

/** Codecs of {@link Sleuth}. */
final class SleuthCodecs {
    private static final Codec<Sleuth.Board.Link> LINK = StrictCodec.of(RecordCodecBuilder.mapCodec(i -> i.group(
                    req("a", Primitives.LOCAL).forGetter(Sleuth.Board.Link::a),
                    req("b", Primitives.LOCAL).forGetter(Sleuth.Board.Link::b))
            .apply(i, Sleuth.Board.Link::new)));

    private static final Codec<Sleuth.Inquiry.Claim> CLAIM = StrictCodec.of(RecordCodecBuilder.mapCodec(i -> i.group(
                    req("text", Primitives.TEXT_KEY).forGetter(Sleuth.Inquiry.Claim::text),
                    opt("lie", Codec.BOOL, false).forGetter(Sleuth.Inquiry.Claim::lie),
                    opt("proof", Primitives.LOCAL).forGetter(Sleuth.Inquiry.Claim::proof),
                    opt("truth", Primitives.TEXT_KEY).forGetter(Sleuth.Inquiry.Claim::truth))
            .apply(i, Sleuth.Inquiry.Claim::new)));

    private static final Codec<Sleuth.Photo.Subject> SUBJECT = StrictCodec.of(RecordCodecBuilder.mapCodec(i -> i.group(
                    req("id", Primitives.LOCAL).forGetter(Sleuth.Photo.Subject::id),
                    req("text", Primitives.TEXT_KEY).forGetter(Sleuth.Photo.Subject::text),
                    opt("npc", Primitives.ID).forGetter(Sleuth.Photo.Subject::npc),
                    opt("pos", V3.CODEC).forGetter(Sleuth.Photo.Subject::pos),
                    opt("anchor", Primitives.ANCHOR).forGetter(Sleuth.Photo.Subject::anchor),
                    opt("far", Primitives.doubleRange(1, 64), 14.0).forGetter(Sleuth.Photo.Subject::far),
                    opt("do", NESTED, List.<Action>of()).forGetter(Sleuth.Photo.Subject::actions))
            .apply(i, Sleuth.Photo.Subject::new)));

    private static final Codec<Sleuth.Vision.Trace> TRACE = StrictCodec.of(RecordCodecBuilder.mapCodec(i -> i.group(
                    req("path", IndexedListCodec.of(V3.CODEC, 1, 256)).forGetter(Sleuth.Vision.Trace::path),
                    opt("anchor", Primitives.ANCHOR).forGetter(Sleuth.Vision.Trace::anchor),
                    opt("text", Primitives.TEXT_KEY).forGetter(Sleuth.Vision.Trace::text),
                    opt("color", Primitives.COLOR_RGB).forGetter(Sleuth.Vision.Trace::color),
                    opt("do", NESTED, List.<Action>of()).forGetter(Sleuth.Vision.Trace::actions))
            .apply(i, Sleuth.Vision.Trace::new)));

    private SleuthCodecs() {}

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "clue",
                        RecordCodecBuilder.<Sleuth.Clue>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Sleuth.Clue::on),
                                        req("id", Primitives.LOCAL).forGetter(Sleuth.Clue::id),
                                        opt("text", Codec.STRING, "").forGetter(Sleuth.Clue::text),
                                        opt("item", Primitives.ID).forGetter(Sleuth.Clue::item))
                                .apply(i, Sleuth.Clue::new)))
                .add(
                        "board",
                        RecordCodecBuilder.<Sleuth.Board>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Sleuth.Board::on),
                                        opt("title", Codec.STRING, "").forGetter(Sleuth.Board::title),
                                        opt("clues", IndexedListCodec.of(Primitives.LOCAL, 0, 16), List.<String>of())
                                                .forGetter(Sleuth.Board::clues),
                                        opt("links", IndexedListCodec.of(LINK, 0, 32), List.<Sleuth.Board.Link>of())
                                                .forGetter(Sleuth.Board::links),
                                        opt("look", Places.BoardLook.CODEC, Places.BoardLook.RAIN)
                                                .forGetter(Sleuth.Board::look),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Sleuth.Board::anchor),
                                        opt("solved", NESTED, List.<Action>of()).forGetter(Sleuth.Board::solved))
                                .apply(i, Sleuth.Board::new)))
                .add(
                        "inquiry",
                        RecordCodecBuilder.<Sleuth.Inquiry>mapCodec(i -> i.group(
                                        req("npc", Primitives.ID).forGetter(Sleuth.Inquiry::npc),
                                        opt("intro", Primitives.TEXT_KEY).forGetter(Sleuth.Inquiry::intro),
                                        req("claims", IndexedListCodec.of(CLAIM, 1, 32))
                                                .forGetter(Sleuth.Inquiry::claims),
                                        opt("patience", Primitives.intRange(1, 20), 3)
                                                .forGetter(Sleuth.Inquiry::patience),
                                        opt("won", NESTED, List.<Action>of()).forGetter(Sleuth.Inquiry::won),
                                        opt("lost", NESTED, List.<Action>of()).forGetter(Sleuth.Inquiry::lost))
                                .apply(i, Sleuth.Inquiry::new)))
                .add(
                        "photo",
                        RecordCodecBuilder.<Sleuth.Photo>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Sleuth.Photo::on),
                                        opt(
                                                        "subjects",
                                                        IndexedListCodec.of(SUBJECT, 0, 32),
                                                        List.<Sleuth.Photo.Subject>of())
                                                .forGetter(Sleuth.Photo::subjects))
                                .apply(i, Sleuth.Photo::new)))
                .add(
                        "vision",
                        RecordCodecBuilder.<Sleuth.Vision>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Sleuth.Vision::on),
                                        opt("traces", IndexedListCodec.of(TRACE, 0, 64), List.<Sleuth.Vision.Trace>of())
                                                .forGetter(Sleuth.Vision::traces))
                                .apply(i, Sleuth.Vision::new)))
                .add(
                        "focus",
                        RecordCodecBuilder.<Sleuth.Focus>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Sleuth.Focus::on),
                                        opt("seconds", Primitives.doubleRange(0, 3600), 8.0)
                                                .forGetter(Sleuth.Focus::seconds),
                                        opt("refill", Primitives.doubleRange(0, 3600), 16.0)
                                                .forGetter(Sleuth.Focus::refill),
                                        opt("beings", Codec.BOOL, true).forGetter(Sleuth.Focus::beings),
                                        opt("slow", Codec.BOOL, true).forGetter(Sleuth.Focus::slow),
                                        opt("look", Enums.Look.CODEC, Enums.Look.SEPIA)
                                                .forGetter(Sleuth.Focus::look))
                                .apply(i, Sleuth.Focus::new)));
    }
}
