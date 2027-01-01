package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** In which order the fields of a part are shown: the main things first (D53). */
final class FormOrder {
    private FormOrder() {}

    private static final Map<String, List<String>> ORDER = Map.ofEntries(
            Map.entry(
                    "doc:trigger",
                    List.of(
                            "when",
                            "does",
                            "of",
                            "count",
                            "hour",
                            "shape",
                            "anchor",
                            "prompt",
                            "require",
                            "repeat",
                            "cooldown",
                            "actions")),
            Map.entry("doc:realm", List.of("name", "about", "anchor", "color", "item", "state", "require", "shut", "changes", "first", "enter")),
            Map.entry("doc:panel", List.of("name", "window", "dim", "always", "key", "hides", "require", "parts")),
            Map.entry("drawn:p_text", List.of("text", "of", "most", "color", "look", "back", "actions", "require", "side", "at", "size")),
            Map.entry("drawn:p_bar", List.of("of", "most", "color", "back", "look", "way", "picture", "require", "side", "at", "size")),
            Map.entry("drawn:p_row", List.of("of", "most", "item", "picture", "way", "look", "require", "side", "at", "size")),
            Map.entry("drawn:p_item", List.of("item", "of", "text", "color", "look", "back", "actions", "require", "side", "at", "size")),
            Map.entry("drawn:p_slot", List.of("slot", "look", "back", "color", "picture", "require", "side", "at", "size")),
            Map.entry("drawn:p_button", List.of("text", "actions", "item", "picture", "of", "look", "back", "color", "require", "side", "at", "size")),
            Map.entry("drawn:p_picture", List.of("picture", "look", "back", "actions", "require", "side", "at", "size")),
            Map.entry("drawn:p_box", List.of("look", "back", "color", "most", "require", "side", "at", "size")),
            Map.entry("realm_change", List.of("require", "state", "name", "about", "anchor", "color", "item", "shut")),
            Map.entry(
                    "doc:npc",
                    List.of(
                            "name",
                            "unknownName",
                            Offers.STANDS,
                            "dialogue",
                            "talks",
                            "interaction",
                            "bond",
                            "reacts",
                            "day",
                            "routine",
                            "patrol",
                            "mainhand",
                            "offhand",
                            "wears",
                            "gender",
                            "model",
                            "looks",
                            "idle",
                            "walk",
                            "run",
                            "speed",
                            "doors",
                            "nameplate",
                            "nameColor",
                            "lookAt")),
            Map.entry("model", List.of("kind", "bust", "height", "skin", "slim")),
            Map.entry("routine", List.of("steps", "begins", "ends", "speed", "anchor")),
            Map.entry("npc_talk", List.of("dialogue", "require", "often", "mark")),
            Map.entry("npc_look", List.of("require", "model", "name")),
            Map.entry(
                    "doc:quest",
                    List.of("title", "description", "giver", "objectives", "rewards", "onComplete", "next")),
            Map.entry(
                    "doc:project",
                    List.of(
                            "title",
                            "author",
                            "start",
                            "autoStart",
                            "chapters",
                            "endings",
                            "titles",
                            "style",
                            "wounds",
                            "hunger",
                            "bag",
                            "focus",
                            "map",
                            "growth",
                            "fragments",
                            "trade",
                            "stall",
                            "belt",
                            "sky",
                            "fine",
                            "swaps",
                            "moves",
                            "face")),
            Map.entry(
                    "settings",
                    List.of(
                            "presentation",
                            "autoAdvance",
                            "hands",
                            "meanwhile",
                            "away",
                            "far",
                            "calls",
                            "typewriterCps",
                            "letters",
                            "skippable",
                            "film")),
            Map.entry("node:line", List.of("speaker", "to", "text", "instead", "acts", "mood", "anim")),
            Map.entry("node:until", List.of("when", "npc", "says", "every", "timeout", "timeoutNext")),
            Map.entry(
                    "cue",
                    List.of(
                            "act",
                            "who",
                            "to",
                            "anim",
                            "mood",
                            "item",
                            "how",
                            "pos",
                            "anchor",
                            "seconds",
                            "speed",
                            "head",
                            "view",
                            "do",
                            "meanwhile",
                            "at")),
            Map.entry("node:branch", List.of("cases", "else")),
            Map.entry("case", List.of("if", "next")),
            Map.entry("night", List.of("hour", "wakes", "chance", "require", "do")),
            Map.entry("doc:scene", List.of("mode", "reach", "always", "when", "anchor", "stays", "duration")),
            Map.entry("track", List.of("type", "target")),
            Map.entry("harm", List.of("by", "kind", "part", "power", "chance")),
            Map.entry(
                    "cure",
                    List.of(
                            "item", "way", "kind", "part", "seconds", "power", "lasts", "clean", "numb", "potion",
                            "time")),
            Map.entry("ware", List.of("item", "count", "price", "pay", "limit", "require", "do")),
            Map.entry("action:timer", List.of("text", "ticks", "do", "name")),
            Map.entry("chance", List.of("chance", "do")),
            Map.entry(
                    "hero",
                    List.of(
                            "hero", "about", "doing", "near", "taken", "anchor", "pos", "items", "health", "speed",
                            "power", "can")),
            Map.entry(
                    "action:hunger",
                    List.of("add", "days", "heal", "varied", "warm", "gives", "harm", "hungry", "empty")),
            Map.entry("action:bag", List.of("slots", "width", "height", "belts", "lamp", "packs", "sizes")),
            Map.entry("sized", List.of("item", "width", "height")),
            Map.entry("pack", List.of("item", "width", "height", "look")),
            Map.entry("girdle", List.of("item", "slots", "weapons", "lights", "hidden")),
            Map.entry(
                    "action:hunt",
                    List.of("npc", "path", "anchor", "sees", "hears", "speed", "looks", "seconds", "caught", "then")),
            Map.entry("action:hide", List.of("blocks", "breath")),
            Map.entry(
                    "action:handlight", List.of("item", "shape", "minutes", "fuel", "reach", "color", "weak", "empty")),
            Map.entry(
                    "action:unseen",
                    List.of("name", "does", "anchor", "pos", "to", "block", "near", "delay", "times", "sound", "then")),
            Map.entry(
                    "action:corridor",
                    List.of("name rounds walls anchor pos turn long wide tall endless dark then".split(" "))),
            Map.entry("action:lens", List.of("item shows hidden body color reach minutes fuel empty".split(" "))),
            Map.entry("action:offer", List.of("npc item count title text must looks seconds taken refused".split(" "))),
            Map.entry("action:ask", List.of("npc wants all takes roll seconds other refused then".split(" "))),
            Map.entry("action:errand", List.of("npc", "anchor", "steps", "speed", "again", "then")),
            Map.entry(
                    "action:chat",
                    List.of("speech moves path anchor speed hear notice trace pause again heard noticed then"
                            .split(" "))),
            Map.entry("chat_line", List.of("npc say mood anim item quiet seconds do".split(" "))),
            Map.entry(
                    "react",
                    List.of("to item near seconds bond often says mood anim moves again require do last".split(" "))),
            Map.entry("option", List.of("by", "text", "next")),
            Map.entry("step", List.of("how", "pos", "item", "anim", "turn", "seconds", "say", "do")),
            Map.entry("want", List.of("item", "count", "keep", "mood", "do")),
            Map.entry("hidden", List.of("npc", "text", "anchor", "pos", "size", "color", "do")),
            Map.entry("round", List.of("build", "unlit", "from", "to", "do")),
            Map.entry(
                    "action:glass",
                    List.of(
                            "name kind shows npc late guest room anchor pos turn wide tall glass border frame looks then"
                                    .split(" "))),
            Map.entry(
                    "action:statue",
                    List.of("npc material anchor pos poses speed blinks dark seconds caught then".split(" "))),
            Map.entry("action:noise", List.of("anchor", "pos", "loud", "sound")),
            Map.entry("swap", List.of("missing", "use")),
            Map.entry("action:push", List.of("up", "forward", "anchor")),
            Map.entry("action:potion", List.of("potion", "seconds", "power", "quiet", "on")),
            Map.entry("action:summon", List.of("entity", "count", "anchor", "radius", "angry", "then", "name", "on")),
            Map.entry(
                    "action:outdoors",
                    List.of(
                            "tone",
                            "bright",
                            "contrast",
                            "colour",
                            "warm",
                            "shadows",
                            "water",
                            "lamps",
                            "soft",
                            "sky",
                            "clouds",
                            "glare",
                            "on")),
            Map.entry("action:belt", List.of("look", "health", "food", "items", "level", "quiet")),
            Map.entry("action:fear", List.of("visions", "rise", "calm", "npc", "monsters", "meter", "full")),
            Map.entry(
                    "action:wounds",
                    List.of(
                            "hurt", "kind", "power", "heal", "hits", "falls", "burns", "harms", "chance", "cures",
                            "kit", "mend", "meter", "healed")),
            Map.entry(
                    "action:dream",
                    List.of(
                            "kind",
                            "anchor",
                            "pos",
                            "seconds",
                            "back",
                            "far",
                            "gravity",
                            "speed",
                            "look",
                            "floating",
                            "then")),
            Map.entry(
                    "action:camp",
                    List.of("people", "anchor", "pos", "hour", "until", "sleep", "wait", "night", "slept", "then")),
            Map.entry("action:device", List.of("by", "look", "contacts")),
            Map.entry("action:call", List.of("npc", "name", "talk", "by", "look", "at", "seconds", "missed", "then")),
            Map.entry("action:map", List.of("look", "places", "from", "open", "time", "show", "size", "map")),
            Map.entry("action:boss", List.of("npc name look health damage speed room item phases won lost".split(" "))),
            Map.entry("action:board", List.of("title", "look", "anchor", "clues", "links", "solved")),
            Map.entry("action:shop", List.of("text", "npc", "look", "anchor", "friends", "goods")),
            Map.entry("action:duel", List.of("npc", "look", "lives", "foe", "time", "item", "won", "lost")),
            Map.entry("action:code", List.of("text", "answer", "look", "tries", "right", "wrong")),
            Map.entry("action:screen_text", List.of("text", "at", "size", "color", "comes", "ticks", "fadeIn", "fadeOut", "align", "gap", "wide", "bold", "shade")),
            Map.entry("action:title", List.of("text", "sub", "ticks", "look")),
            Map.entry("action:previously", List.of("title", "last", "look", "then")),
            Map.entry("action:credits", List.of("lines", "speed", "look", "then")),
            Map.entry("action:moment", List.of("text", "kind", "lasts", "picture", "after")),
            Map.entry(
                    "action:growth",
                    List.of("look", "figure", "where", "fades", "keep", "skills", "kinds", "earn", "deeds")),
            Map.entry("skill", List.of("name", "about", "item", "holds", "gives", "at", "then", "id")),
            Map.entry("gift", List.of("kind", "with", "what", "much")),
            Map.entry("deed", List.of("name", "kind", "does", "of", "count", "id")),
            Map.entry(
                    "action:skip",
                    List.of(
                            "text", "sub", "anchor", "pos", "turn", "with", "hour", "weather", "dark", "fade", "look",
                            "all", "do", "then")),
            Map.entry("action:stand", List.of("npc", "how", "anchor", "pos", "turn", "anim")),
            Map.entry("fellow", List.of("npc", "how", "anchor", "pos", "turn", "anim")),
            Map.entry("action:scatter", List.of("count", "anchor", "radius", "then", "id")),
            Map.entry("action:purse", List.of("every", "least", "most", "loses", "on")),
            Map.entry("action:memory_moth", List.of("text", "kind", "anchor", "hops", "lasts", "then")),
            Map.entry("memory_kind", List.of("name", "color", "item", "id")),
            Map.entry("action:comic", List.of("style", "panels", "then")),
            Map.entry("panel", List.of("picture", "size", "words", "sound", "shake", "turn", "zoom", "shift")),
            Map.entry("comic_words", List.of("text", "kind", "at", "to")),
            Map.entry("credit", List.of("npc", "name", "role", "text", "move")),
            Map.entry("wall_look", List.of("as", "wall", "letters")),
            Map.entry("titles", List.of("look", "previously", "last")),
            Map.entry("action:map_place", List.of("place", "known", "show", "map")),
            Map.entry(
                    "place",
                    List.of(
                            "name", "about", "anchor", "pos", "icon", "known", "travel", "near", "require", "found",
                            "then", "id")),
            Map.entry("contact", List.of("npc", "name", "talk", "at", "anchor", "pos", "far", "require")),
            Map.entry("guest", List.of("npc", "talk", "doing", "require")),
            Map.entry("action:bond", List.of("npc", "add", "set", "often", "quiet")),
            Map.entry("action:once", List.of("often", "do", "else")),
            Map.entry("ties", List.of("start", "names")),
            Map.entry("tie", List.of("from", "name")),
            Map.entry("vote", List.of("time", "tie", "reach")),
            Map.entry("other_words", List.of("if", "text", "mood", "anim", "voice", "acts")),
            Map.entry("action:heroes", List.of("cast", "as", "offer", "open", "must", "seconds", "fly", "then")),
            Map.entry(
                    "action:move",
                    List.of("gait", "idle", "speed", "perspective", "text", "pos", "anchor", "radius", "then")));

    /** What is set, the main things first where the file has them mixed. */
    /** @param offered what is not set yet and shown all the same */
    static List<String> of(String context, JsonObject o, List<String> offered) {
        List<String> all = new ArrayList<>(ORDER.getOrDefault(context, List.of("kind")));
        all.removeIf(k -> !o.has(k) && !offered.contains(k));
        for (String k : o.keySet()) if (!all.contains(k)) all.add(k);
        for (String k : offered) if (!all.contains(k)) all.add(k);
        return all;
    }
}
