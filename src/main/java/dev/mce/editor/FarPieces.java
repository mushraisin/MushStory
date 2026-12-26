package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import java.util.List;
import java.util.Map;

/** Talks by radio, by phone and in a mirror (D105); same notation as {@link Pieces}. */
final class FarPieces {
    private FarPieces() {}

    /** With what a talk is held, or with which gesture an answer is given (D123). */
    static String by(String path, String type) {
        if (path.contains("options[")) return "nod shake away silent";
        return type.matches("device|call") ? "radio phone mirror" : "";
    }

    static final List<Piece> ACTIONS = List.of(
            p("device", "{'type':'device','by':'radio','contacts':[{'npc':'@npc','talk':'@dialogue'}]}"),
            p("device_phone", "{'type':'device','by':'phone','contacts':[{'npc':'@npc','talk':'@dialogue'}]}"),
            p("device_mirror", "{'type':'device','by':'mirror','contacts':[{'npc':'@npc','talk':'@dialogue'}]}"),
            p("device_off", "{'type':'device','by':'radio','on':false}"),
            p("call", "{'type':'call','by':'phone','npc':'@npc','talk':'@dialogue'}"),
            p("call_radio", "{'type':'call','by':'radio','npc':'@npc','talk':'@dialogue'}"),
            p("call_mirror", "{'type':'call','by':'mirror','npc':'@npc','talk':'@dialogue'}"));

    static final List<Piece> CONTACTS = List.of(
            p("contact", "{'npc':'@npc','talk':'@dialogue'}"),
            p("contact", "contact_named", "{'name':'@text','talk':'@dialogue'}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:device",
            List.of(
                    p("on", "false"),
                    p("by", "'phone'"),
                    p("look", "device_look", "'cabinet'"),
                    p("gives", "device_gives", "false"),
                    p("contacts", "[{'npc':'@npc','talk':'@dialogue'}]")),
            "action:call",
            List.of(
                    p("by", "'phone'"),
                    p("look", "device_look", "'cabinet'"),
                    p("npc", "'@npc'"),
                    p("name", "'@text'"),
                    p("at", "96.5"),
                    p("seconds", "20"),
                    p("missed", "[{'type':'message','text':'@text'}]"),
                    p("then", "[{'type':'message','text':'@text'}]")));

    /** Of one who can be reached; asked for by {@link NpcPieces}, as conditions come later than actions. */
    static final List<Piece> CONTACT = List.of(
            p("npc", "'@npc'"),
            p("name", "'@text'"),
            p("talk", "'@dialogue'"),
            p("at", "96.5"),
            p("anchor", "'@anchor'"),
            p("pos", "[0,0,0]"),
            p("far", "60"));
}
