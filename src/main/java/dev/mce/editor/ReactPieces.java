package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** What a character does about the player (D119); same notation as {@link Pieces}. */
final class ReactPieces {
    private ReactPieces() {}

    /** Each stands for something that is noticed; what is done about it is the usual until the author says more. */
    static final List<Piece> REACTS = List.of(
            p("react_weapon", "{'to':'weapon','says':['@text','@text']}"),
            p("react_aim", "{'to':'aim','says':['@text']}"),
            p("react_hit", "{'to':'hit','says':['@text']}"),
            p("react_bump", "{'to':'bump','says':['@text']}"),
            p("react_wound", "{'to':'wound','says':['@text']}"),
            p("react_stare", "{'to':'stare','says':['@text']}"),
            p("react_light", "{'to':'light','says':['@text']}"),
            p("react_steals", "{'to':'steals','says':['@text']}"),
            p("react_breaks", "{'to':'breaks','says':['@text']}"),
            p("react_kills", "{'to':'kills','says':['@text']}"),
            p("react_holds", "{'to':'holds','item':'minecraft:poppy','mood':'happy','says':['@text']}"),
            p("react_wears", "{'to':'wears','item':'minecraft:carved_pumpkin','says':['@text']}"),
            p("react_gift", "{'to':'gift','item':'minecraft:poppy','bond':10,'mood':'happy','says':['@text']}"),
            p("react_helps", "{'to':'helps','bond':5,'mood':'happy','says':['@text']}"),
            p("react_sneak", "{'to':'sneak','says':['@text']}"),
            p("react_near", "{'to':'near','says':['@text']}"));

    static final List<Piece> SAYS = List.of(p("said", "'@text'"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "react",
            Piece.join(
                    List.of(
                            p("item", "'minecraft:iron_sword'"),
                            p("near", "7"),
                            p("seconds", "2"),
                            p("says", "['@text']"),
                            p("mood", "'angry'"),
                            p("anim", "'mce:cross_arms'"),
                            p("moves", "'back'"),
                            p("again", "10"),
                            p("bond", "-5"),
                            p("often", "'once'"),
                            p("do", "[{'type':'message','text':'@text'}]"),
                            p("last", "[{'type':'message','text':'@text'}]")),
                    ConditionPieces.of("require")));

    static String closed(DocTree.Row r) {
        if (r.key().equals("trace")) return "dust bars wave";
        if (r.key().equals("signs")) return "heads mirror spark";
        if (r.key().equals("moves") && !r.path().contains("reacts[")) return "come walk stay";
        if (!r.path().contains("reacts[")) return "";
        return r.key().equals("moves")
                ? "stay back flee come"
                : "weapon aim holds wears wound stare light sneak near bump hit steals breaks kills helps gift";
    }
}
