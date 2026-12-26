package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Fragments, the money of the mod (D168); same notation as {@link Pieces}. */
final class MoneyPieces {
    private MoneyPieces() {}

    static final List<Piece> ACTIONS = List.of(
            p("money_give", "{'type':'give','item':'mce:fragment','count':10}"),
            p("money_take", "{'type':'give','item':'mce:fragment','count':10,'take':true}"),
            p("scatter", "{'type':'scatter','count':5,'anchor':'@anchor'}"),
            p("purse", "{'type':'purse','every':12,'least':3,'most':7,'loses':25}"),
            p("purse_off", "{'type':'purse','on':false}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:scatter",
            List.of(
                    p("anchor", "'@anchor'"),
                    p("count", "12"),
                    p("radius", "3.0"),
                    p("id", "scatter_id", "'@id'"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "action:purse",
            List.of(p("every", "20"), p("least", "3"), p("most", "7"), p("loses", "0"), p("on", "false")));
}
