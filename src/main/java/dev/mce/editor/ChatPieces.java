package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Characters who talk to each other (D122); same notation as {@link Pieces}. */
final class ChatPieces {
    private ChatPieces() {}

    private static final String TWO = "'speech':[{'npc':'@npc','say':'@text'},{'npc':'@other_npc','say':'@text'}]";

    static final List<Piece> ACTIONS = List.of(
            p("chat", "{'type':'chat'," + TWO + "}"),
            p(
                    "chat_secret",
                    "{'type':'chat'," + TWO
                            + ",'notice':5,'heard':[{'type':'message','text':'@text'}],'noticed':[{'type':'message','text':'@text'}]}"),
            p("chat_join", "{'type':'chat'," + TWO + ",'joined':[{'type':'dialogue','dialogue':'@dialogue'}]}"),
            p("chat_walk", "{'type':'chat','moves':'walk','anchor':'@anchor','path':[[0,0,0],[6,0,0]]," + TWO + "}"),
            p(
                    "chat_trade",
                    "{'type':'chat','speech':[{'npc':'@npc','say':'@text','item':'mce:fragment'},{'npc':'@other_npc','say':'@text','item':'minecraft:bread'}]}"),
            p(
                    "chat_quarrel",
                    "{'type':'chat','speech':[{'npc':'@npc','say':'@text','mood':'angry'},{'npc':'@other_npc','say':'@text','mood':'angry'}]}"),
            p("chat_off", "{'type':'chat','on':false}"));

    static final List<Piece> LINES = List.of(
            p("chat_line", "{'npc':'@turn_npc','say':'@text'}"),
            p("chat_whisper", "{'npc':'@turn_npc','say':'@text','quiet':true}"),
            p("chat_gives", "{'npc':'@turn_npc','item':'mce:fragment'}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:chat",
            List.of(
                    p("on", "false"),
                    p("id", "'talk'"),
                    p("speech", "[{'npc':'@npc','say':'@text'}]"),
                    p("moves", "'walk'"),
                    p("path", "[[0,0,0],[6,0,0]]"),
                    p("anchor", "'@anchor'"),
                    p("speed", "0.6"),
                    p("hear", "14"),
                    p("notice", "5"),
                    p("trace", "'bars'"),
                    p("pause", "1"),
                    p("again", "true"),
                    p("heard", "[{'type':'message','text':'@text'}]"),
                    p("noticed", "[{'type':'message','text':'@text'}]"),
                    p("joined", "[{'type':'dialogue','dialogue':'@dialogue'}]"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "chat_line",
            List.of(
                    p("say", "'@text'"),
                    p("mood", "'happy'"),
                    p("anim", "'mce:nod'"),
                    p("item", "'mce:fragment'"),
                    p("quiet", "true"),
                    p("seconds", "3"),
                    p("do", "[{'type':'message','text':'@text'}]")));
}
