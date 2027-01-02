package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Cue;
import dev.mce.data.model.V3;
import dev.mce.editor.DialogueGraph.Port;
import dev.mce.editor.FilmBody.At;
import dev.mce.runtime.anim.Speech;
import dev.mce.runtime.anim.Typing;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A talk made into a scene, only to be looked at beside its page (D185): who is where at every line, what they do at
 * which word. The way through the talk leads to the picked part and goes on from there.
 */
final class TalkFilm {
    private static final double NEAR = 2.2;

    /** What is done at a block: from where, where the body is then, with which movement. */
    record Deed(V3 stands, At rests, double yaw, String anim, boolean lasts) {}

    /** What a talk is not able to know by itself. */
    interface World {
        /** Where a character is before the talk; null: they are not there yet. */
        At stands(String npc);

        /** A place in the space of the picture, null when it is not in this world. */
        V3 place(String anchor, V3 pos);

        Deed deed(V3 at, String how, V3 from);

        String words(String key);

        AnimDef anim(String id);
    }

    /**
     * When something is seen.
     *
     * @param item which of the other words of a line, -1 for its own
     * @param act which of what happens there, -1 for all of it
     */
    record Mark(int node, int item, int act, int from, int till) {}

    /** @param names the characters by what they are called in the picture */
    record Film(JsonObject scene, List<Mark> marks, Map<String, String> names, Map<String, String> texts) {
        Mark mark(int node, int item, int act) {
            for (Mark m : marks) if (m.node() == node && m.item() == item && m.act() == act) return m;
            return act < 0 ? null : mark(node, item, -1);
        }

        /** The part that is going on at a moment. */
        Mark at(int time) {
            Mark out = null;
            for (Mark m : marks) if (m.act() < 0 && m.from() <= time) out = m;
            return out;
        }

        int length() {
            return SceneKeys.duration(scene);
        }

        String npc(String id) {
            return names.getOrDefault(id, Cue.PLAYER);
        }
    }

    private final DialogueGraph graph;
    private final World world;
    private final Map<String, FilmBody> bodies = new LinkedHashMap<>();
    private final Map<String, String> names = new LinkedHashMap<>(), texts = new HashMap<>(), moods = new HashMap<>();
    private final List<Mark> marks = new ArrayList<>();
    private final JsonArray subtitles = new JsonArray(), events = new JsonArray();
    private FilmBody speaker;
    private String to = Cue.PLAYER;
    private int node, item;

    private TalkFilm(DialogueGraph graph, JsonObject doc, World world) {
        this.graph = graph;
        this.world = world;
        bodies.put(Cue.PLAYER, new FilmBody(Cue.PLAYER, new At(V3.ZERO, 0), true));
        for (String npc : Cast.of(doc)) {
            String base = npc.substring(npc.indexOf(':') + 1).replaceAll("[^a-z0-9_]", "_"), id = base;
            for (int n = 2; id.equals(Cue.PLAYER) || names.containsKey(id); n++) id = base + n;
            At at = world.stands(npc);
            names.put(id, npc);
            bodies.put(npc, new FilmBody(id, at == null ? new At(V3.ZERO, 0) : at, at != null));
        }
        FilmBody first = bodies.values().stream().skip(1).filter(b -> !b.gone).findFirst().orElse(null);
        if (first != null) bodies.get(Cue.PLAYER).turn(0, FilmBody.yaw(V3.ZERO, first.at(0).pos()));
    }

    /**
     * @param picked the part that is worked on, -1 for the first
     * @param item which of its other words are said, -1 for its own
     * @param way the answer the talk goes on with after the picked part, or null for the first
     */
    static Film of(JsonObject doc, DialogueGraph graph, int picked, int item, Port way, World world) {
        TalkFilm f = new TalkFilm(graph, doc, world);
        int t = 0;
        for (int i : Route.of(graph, picked, way)) {
            f.node = i;
            f.item = i == picked ? item : -1;
            t = f.part(graph.node(i), t);
        }
        return new Film(TalkReel.of(t, f.names, f.bodies.values(), f.subtitles, f.events), f.marks, f.names, f.texts);
    }

    // --- parts ---

    private int part(JsonObject n, int t) {
        String type = DialogueGraph.text(n, "type");
        int from = t;
        switch (type) {
            case "line" -> t = line(n, t);
            case "act" -> t = mime(n, t);
            case "wait" -> t += Math.clamp(n.has("ticks") ? n.get("ticks").getAsInt() : 20, 4, 60);
            case "choice" -> {
                heed(t, bodies.get(Cue.PLAYER));
                t += 30;
            }
            case "start", "end" -> {}
            default -> t += 6;
        }
        marks.add(new Mark(node, item, -1, from, t));
        return t;
    }

    private JsonObject said(JsonObject line) {
        List<JsonElement> all = DialogueGraph.list(line, "instead");
        return item >= 0 && item < all.size() ? all.get(item).getAsJsonObject() : line;
    }

    /** When each one is done with what they were sent for. */
    private final Map<String, Integer> ends = new HashMap<>();

    private int line(JsonObject n, int t) {
        JsonObject said = said(n);
        String who = DialogueGraph.text(n, "speaker"), words = world.words(DialogueGraph.text(said, "text"));
        to = n.has("to") ? DialogueGraph.text(n, "to") : Cue.PLAYER;
        speaker = bodies.get(who);
        List<JsonObject> acts = new ArrayList<>();
        DialogueGraph.list(said, "acts").forEach(a -> acts.add(a.getAsJsonObject()));
        List<Typing.Mark> stops = acts.stream()
                .map(a -> new Typing.Mark(word(a), CuePieces.pause(a) ? pause(a) : 0))
                .toList();
        Typing typing = new Typing(words, Typing.pace(Typing.WITH_REMARKS, 1, true), stops);
        int reads = Math.max(Speech.reads(words), (int) Math.ceil(typing.end()) + 12);
        int ticks = n.has("ticks") ? Math.max(1, n.get("ticks").getAsInt()) : reads;
        if (speaker != null) {
            heed(t, speaker);
            FilmBody whom = bodies.get(to);
            if (whom != null) speaker.heed(t, whom);
            if (said.has("anim")) move(speaker, t, DialogueGraph.text(said, "anim"));
        }
        int held = 0, first = 0; // the words wait for whoever is sent somewhere, before the first one too
        for (int i = 0; i < acts.size(); i++) {
            JsonObject a = acts.get(i);
            int come = t + held + (int) Math.round(typing.when(i)), at = after(acts, i, come);
            int till = Math.max(at, CuePieces.until(a) ? until(a, at) : cue(a, at));
            marks.add(new Mark(node, item, i, at, till));
            ends(a, till);
            if (holds(a)) held += till - come;
            if (word(a) == 0) first = held;
        }
        subtitle(said, n, t + first, ticks + held - first, words);
        return t + ticks + held;
    }

    /** What comes next waits for it, as in the game. */
    private static boolean holds(JsonObject a) {
        boolean meanwhile = a.has("meanwhile") && a.get("meanwhile").getAsBoolean();
        return CuePieces.until(a) || !meanwhile && CuePieces.act(a).matches("go|use|leave|give|take");
    }

    private String doer(JsonObject a) {
        return a.has("who") ? DialogueGraph.text(a, "who") : speaker == null ? "" : names.getOrDefault(speaker.id, speaker.id);
    }

    private void ends(JsonObject a, int till) {
        if (CuePieces.act(a).matches("go|use|leave|give|take")) ends.merge(doer(a), till, Math::max);
    }

    private int until(JsonObject a, int t) {
        return Math.max(t, ends.getOrDefault(doer(a), t));
    }

    /** One who is on the way while others speak goes on from there. */
    private int after(List<JsonObject> acts, int i, int at) {
        JsonObject a = acts.get(i);
        if (!CuePieces.act(a).matches("go|use|follow|leave")) return at;
        for (int k = i - 1; k >= 0; k--) {
            JsonObject b = acts.get(k);
            if (holds(b) || !CuePieces.act(b).matches("go|use") || !DialogueGraph.text(a, "who").equals(DialogueGraph.text(b, "who"))) continue;
            for (Mark m : marks) if (m.node() == node && m.item() == item && m.act() == k) return Math.max(at, m.till());
        }
        return at;
    }

    private void subtitle(JsonObject said, JsonObject n, int t, int ticks, String words) {
        String who = DialogueGraph.text(n, "speaker"), key = DialogueGraph.text(said, "text");
        if (key.isEmpty()) return;
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.addProperty("text", key);
        if (who.contains(":")) k.addProperty("speaker", who);
        k.addProperty("ticks", ticks);
        String mood = said.has("mood") ? DialogueGraph.text(said, "mood") : moods.getOrDefault(who, "");
        if (!mood.isEmpty()) k.addProperty("mood", mood);
        subtitles.add(k);
        texts.put(key, words.isBlank() ? "..." : words);
    }

    private int mime(JsonObject n, int t) {
        List<JsonElement> acts = DialogueGraph.list(n, "acts");
        speaker = null;
        for (int i = 0; i < acts.size(); i++) {
            JsonObject a = acts.get(i).getAsJsonObject();
            int till = CuePieces.until(a) ? until(a, t) : CuePieces.pause(a) ? t + pause(a) : cue(a, t);
            ends(a, till);
            marks.add(new Mark(node, item, i, t, till));
            if (!a.has("meanwhile") || !a.get("meanwhile").getAsBoolean()) t = Math.max(t, till);
        }
        return t;
    }

    /** All who are there attend to whoever it is about now. */
    private void heed(int t, FilmBody who) {
        bodies.forEach((npc, b) -> {
            if (!npc.equals(Cue.PLAYER)) b.heed(t, who);
        });
    }

    // --- what is done ---

    private static int word(JsonObject cue) {
        return cue.has("at") ? cue.get("at").getAsInt() : 0;
    }

    private static int pause(JsonObject cue) {
        return (int) Math.round((cue.has("seconds") ? cue.get("seconds").getAsDouble() : 0.7) * 20);
    }

    /** Where it happens, or null when it is about somebody or the place is not known. */
    V3 aim(JsonObject c) {
        if (!c.has("pos") && !c.has("anchor")) return null;
        return world.place(DialogueGraph.text(c, "anchor"), c.has("pos") ? StepShots.vec(c, "pos") : V3.ZERO);
    }

    /** Somebody does it from {@code t} on; when it is done. */
    private int cue(JsonObject c, int t) {
        clothes(c, t);
        FilmBody b = c.has("who") ? bodies.get(DialogueGraph.text(c, "who")) : speaker;
        if (b == null || !TalkWords.body(c)) return t;
        String act = CuePieces.act(c), anim = DialogueGraph.text(c, "anim");
        if (b.id.equals(Cue.PLAYER) && !act.matches("pose|move|give|take")) return t; // they go where they want
        FilmBody other = bodies.get(DialogueGraph.text(c, "to"));
        V3 aim = aim(c);
        double speed = c.has("speed") ? Math.max(0.05, c.get("speed").getAsDouble()) : 0.8;
        String gait = anim.isEmpty() ? null : anim;
        return switch (act) {
            case "look" -> look(b, c, t, other, aim);
            case "pose" -> {
                AnimDef def = anim.isEmpty() ? null : world.anim(anim);
                b.pose(t, anim, def == null || !def.hold());
                yield t + (def == null ? 6 : def.into());
            }
            case "move" -> move(b, t, anim);
            case "face" -> {
                String mood = DialogueGraph.text(c, "mood");
                moods.put(names.getOrDefault(b.id, Cue.PLAYER), mood);
                b.face(t, FilmBody.face(mood));
                yield t + 6;
            }
            case "hold" -> {
                holds(b, t, DialogueGraph.text(c, "item"));
                yield t + 2;
            }
            case "go" -> aim != null
                    ? b.go(t, aim, speed, gait)
                    : other == null || other.gone ? t : b.near(t, other.at(t).pos(), NEAR, speed, gait);
            case "follow" -> other == null || other.gone ? t : b.near(t, other.at(t).pos(), NEAR, speed, gait);
            case "use" -> aim == null ? t : use(b, c, t, aim, speed);
            case "give", "take" -> passes(b, c, t, other == null ? bodies.get(Cue.PLAYER) : other, act);
            case "come" -> {
                if (aim == null && !b.gone) yield t;
                V3 pos = aim != null ? aim : behind();
                b.jump(t, new At(pos, FilmBody.yaw(pos, bodies.get(Cue.PLAYER).at(t).pos())));
                yield t + 4;
            }
            case "leave" -> {
                int there = aim == null ? t + 1 : b.go(t, aim, speed, gait);
                b.vanish(there);
                yield there;
            }
            case "free" -> {
                b.pose(t, "", false);
                b.look(t, null);
                yield t;
            }
            default -> t;
        };
    }

    /** Whoever comes from nowhere comes from behind the player. */
    private V3 behind() {
        At me = bodies.get(Cue.PLAYER).at(0);
        double a = Math.toRadians(me.yaw() + 140);
        return new V3(me.pos().x() + Math.cos(a) * 5, me.pos().y(), me.pos().z() + Math.sin(a) * 5);
    }

    private int look(FilmBody b, JsonObject c, int t, FilmBody other, V3 aim) {
        At me = b.at(t);
        String whom = DialogueGraph.text(c, "to");
        V3 at = other != null ? other.at(t).pos() : aim;
        if (whom.equals(Cue.AWAY) || whom.equals(Cue.DOWN)) {
            boolean down = whom.equals(Cue.DOWN);
            double a = Math.toRadians(me.yaw() + (down ? 0 : 75)), far = down ? 1.2 : 4;
            at = new V3(
                    me.pos().x() + Math.cos(a) * far, me.pos().y() + (down ? 0 : 1.1), me.pos().z() + Math.sin(a) * far);
        }
        boolean head = c.has("head") && c.get("head").getAsBoolean() || whom.equals(Cue.DOWN);
        if (at == null) {
            b.look(t, null);
            if (speaker != null && speaker != b) b.heed(t, speaker);
            return t;
        }
        b.look(t, other != null ? new JsonPrimitive(other.target()) : SceneKeys.vec(at.x(), at.y(), at.z()));
        double yaw = FilmBody.yaw(me.pos(), at);
        return head ? t + 6 : Math.max(t + 6, b.turn(t, whom.equals(Cue.AWAY) ? yaw - 35 : yaw));
    }

    private int move(FilmBody b, int t, String anim) {
        if (anim.isEmpty()) return t;
        AnimDef def = world.anim(anim);
        int length = def == null ? 20 : def.length();
        b.move(t, anim, length);
        return t + length;
    }

    private int use(FilmBody b, JsonObject c, int t, V3 aim, double speed) {
        Deed d = world.deed(aim, DialogueGraph.text(c, "how"), b.at(t).pos());
        t = b.go(t, d.stands(), speed, null);
        String anim = c.has("anim") ? DialogueGraph.text(c, "anim") : d.anim();
        if (d.rests() != null) {
            int down = b.rest(t, d.rests());
            b.pose(t + 7, anim, true);
            return down;
        }
        t = b.turn(t, d.yaw());
        if (anim.isEmpty()) return t;
        if (!d.lasts()) return move(b, t, anim);
        b.pose(t, anim, true);
        b.fix();
        return t + 10;
    }

    /** What happens in the story is not shown, but a change of clothes is. */
    private void clothes(JsonObject c, int t) {
        JsonArray all = new JsonArray();
        for (JsonElement a : DialogueGraph.list(c, "do"))
            if (a instanceof JsonObject o && DialogueGraph.text(o, "type").equals("dress")) all.add(o);
        if (all.isEmpty()) return;
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.addProperty("action", "do");
        k.add("do", all);
        events.add(k);
    }

    private void holds(FilmBody b, int t, String item) {
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.addProperty("action", "hold");
        k.addProperty("actor", b.id);
        k.addProperty("item", item.isEmpty() ? "minecraft:air" : item);
        events.add(k);
    }

    /** From one to the other; {@code act} is what the one who does it does. */
    private int passes(FilmBody b, JsonObject c, int t, FilmBody other, String act) {
        String item = DialogueGraph.text(c, "item");
        boolean gives = act.equals("give");
        if (gives && !item.isEmpty()) holds(b, t, item);
        int done = move(b, t, "mce:" + act);
        holds(gives ? b : other, t + 9, "");
        if (!item.isEmpty()) holds(gives ? other : b, t + 9, item);
        return done;
    }
}
