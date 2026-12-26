package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** What a movement and its keys may have; same notation as {@link Pieces}. */
final class MovePieces {
    private MovePieces() {}

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "doc:animation",
            List.of(
                    p("loop", "true"),
                    p("hold", "true"),
                    p("blend", "5"),
                    p("into", "10"),
                    p("stride", "2.0"),
                    p("rest", "{'side':'back'}"),
                    p("events", "[{'t':0,'sound':'minecraft:block.bell.use'}]")),
            "anim_rest",
            List.of(p("gap", "5"), p("high", "22")),
            "anim_event",
            List.of(
                    p("sound", "'minecraft:block.bell.use'"),
                    p("volume", "1.0"),
                    p("particle", "'minecraft:happy_villager'"),
                    p("count", "8"),
                    p("shake", "0.3"),
                    p("effect", "'mce:magic'"),
                    p("at", "'right_hand'")),
            "anim_key",
            List.of(
                    p("ease", "'linear'"),
                    p("rot", "{'right_arm':[-90,0,0]}"),
                    p("pos", "{'root':[0,4,0]}"),
                    p("face", "{'lids':[1,1,0]}"),
                    p("facePos", "{'right_brow':[0,0.5,0]}"),
                    p("faceSize", "{'mouth':[1.3,1,1]}")));
}
