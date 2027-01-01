package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.resources.language.I18n;

/**
 * The lines of the scale of a scene (D184): the camera, then everybody with all they do together, things, words,
 * sounds and the rest. A line is made of keys of one or more tracks.
 */
final class CutRows {
    enum Kind {
        CAMERA("camera"),
        BODY("actor"),
        MOVE("actor"),
        ANIM("anim"),
        POSE("pose"),
        DEEDS("event"),
        THING("prop"),
        WORDS("subtitle"),
        TEXT("text"),
        SOUND("audio"),
        SKY("sky"),
        PLANET("planet"),
        SCREEN("event"),
        CHOICE("event"),
        STORY("event"),
        WORLD("world");

        /** The type of the tracks it is made of. */
        final String type;

        Kind(String type) {
            this.type = type;
        }
    }

    /**
     * One key on a line.
     *
     * @param till where its bar ends; the same as {@code from} for a key that is only a moment
     */
    record Item(int track, int number, JsonObject key, String type, int from, int till, String words) {
        boolean bar() {
            return till > from;
        }
    }

    /**
     * @param who the character or the thing it is about, or empty
     * @param track where a new key of this line goes, or -1
     */
    record Row(Kind kind, String who, String name, int track, boolean muted, List<Item> items) {
        boolean inner() {
            return kind == Kind.MOVE || kind == Kind.ANIM || kind == Kind.POSE || kind == Kind.DEEDS;
        }

        List<JsonObject> keys() {
            return items.stream().map(Item::key).toList();
        }

        String id() {
            return kind + " " + who;
        }
    }

    private static final Set<String> CHOICES = Set.of("control", "look", "jump", "checkpoint", "dialogue");
    private static final Set<String> TALES = Set.of("set", "do");

    private final DocTree tree;
    /** Characters whose parts are seen line by line. */
    private final Set<String> open = new HashSet<>();

    private boolean asked;

    CutRows(DocTree tree) {
        this.tree = tree;
    }

    boolean isOpen(String who) {
        return open.contains(who);
    }

    void turn(String who) {
        if (!open.remove(who)) open.add(who);
    }

    static Icon icon(Kind k) {
        return switch (k) {
            case CAMERA -> Icon.CAMERA;
            case BODY -> Icon.NPC;
            case MOVE -> Icon.WALK;
            case ANIM -> Icon.ANIMATION;
            case POSE -> Icon.BONE;
            case DEEDS -> Icon.PUT;
            case THING -> Icon.THING;
            case WORDS -> Icon.TALK;
            case TEXT -> Icon.TEXT;
            case SOUND -> Icon.SOUND;
            case SKY -> Icon.SKY;
            case PLANET -> Icon.PLANET;
            case SCREEN -> Icon.SPARK;
            case CHOICE -> Icon.CHOICE;
            case STORY -> Icon.QUEST;
            case WORLD -> Icon.WORLD;
        };
    }

    static int color(Kind k) {
        return switch (k) {
            case CAMERA -> Ui.gold();
            case BODY, MOVE, ANIM, POSE, DEEDS -> Ui.green();
            case THING -> 0xFFE9C46A;
            case WORDS, TEXT -> Ui.blue();
            case SOUND -> 0xFFD6A3FF;
            case SKY -> 0xFF8FC4F2;
            case PLANET -> 0xFF8FD6A8;
            case CHOICE -> 0xFFF2A0C0;
            case STORY -> 0xFFB9C4DE;
            case WORLD -> 0xFF7FE0D0;
            case SCREEN -> 0xFFFF9D7A;
        };
    }

    /** The colour of a type of a track. */
    static int color(String type) {
        for (Kind k : Kind.values()) if (k.type.equals(type) && k != Kind.DEEDS) return color(k);
        return color(Kind.SCREEN);
    }

    private static String text(JsonObject o, String field) {
        return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : "";
    }

    static boolean muted(JsonObject track) {
        return track.has("muted") && track.get("muted").getAsBoolean();
    }

    private static Kind event(JsonObject key) {
        String action = text(key, "action");
        if (key.has("actor") && (action.equals("hold") || action.equals("touch"))) return Kind.DEEDS;
        return CHOICES.contains(action) ? Kind.CHOICE : TALES.contains(action) ? Kind.STORY : Kind.SCREEN;
    }

    /** All lines from the top on. */
    List<Row> all() {
        Map<Kind, List<Item>> plain = new LinkedHashMap<>();
        Map<Kind, Integer> into = new LinkedHashMap<>();
        Map<Kind, Boolean> off = new LinkedHashMap<>();
        Map<String, Map<Kind, List<Item>>> bodies = new LinkedHashMap<>();
        Map<String, Map<Kind, Integer>> tracks = new LinkedHashMap<>();
        Set<String> silent = new HashSet<>();
        List<Row> things = new ArrayList<>();
        for (Suggest.Option b : Suggest.bodies(tree)) { // also those who do nothing yet
            boolean hero = b.value().equals("player");
            if (!hero) bodies.put(b.value(), new LinkedHashMap<>());
        }
        for (int t = 0; t < SceneKeys.tracks(tree.doc).size(); t++) {
            JsonObject track = SceneKeys.track(tree.doc, t);
            String type = track.get("type").getAsString(), who = text(track, "target");
            List<Item> items = items(t, type);
            switch (type) {
                case "actor", "anim", "pose" -> {
                    Kind k = type.equals("actor") ? Kind.MOVE : type.equals("anim") ? Kind.ANIM : Kind.POSE;
                    of(bodies, who).computeIfAbsent(k, x -> new ArrayList<>()).addAll(items);
                    tracks.computeIfAbsent(who, x -> new LinkedHashMap<>()).putIfAbsent(k, t);
                    if (muted(track)) silent.add(who);
                }
                case "prop" ->
                    things.add(new Row(Kind.THING, who, Script.who(tree, who), t, muted(track), items));
                case "planet" ->
                    things.add(new Row(
                            Kind.PLANET, who, Script.who(tree, who), t, muted(track), items));
                case "event" -> {
                    for (Item i : items) {
                        Kind k = event(i.key);
                        into.putIfAbsent(k, t);
                        if (k == Kind.DEEDS)
                            of(bodies, text(i.key, "actor"))
                                    .computeIfAbsent(k, x -> new ArrayList<>())
                                    .add(i);
                        else plain.computeIfAbsent(k, x -> new ArrayList<>()).add(i);
                        if (muted(track)) off.put(k, true);
                    }
                }
                default -> {
                    Kind k = type.equals("camera")
                            ? Kind.CAMERA
                            : type.equals("subtitle")
                                    ? Kind.WORDS
                                    : type.equals("text") ? Kind.TEXT
                                    : type.equals("audio")
                                            ? Kind.SOUND
                                            : type.equals("sky") ? Kind.SKY : Kind.WORLD;
                    into.putIfAbsent(k, t);
                    plain.computeIfAbsent(k, x -> new ArrayList<>()).addAll(items);
                    if (muted(track)) off.put(k, true);
                }
            }
        }
        if (!asked) { // few characters are seen with all they do at once
            asked = true;
            if (bodies.size() <= 1) open.addAll(bodies.keySet());
        }
        List<Row> out = new ArrayList<>();
        out.add(plain(Kind.CAMERA, plain, into, off));
        bodies.forEach((who, parts) -> body(out, who, parts, tracks.getOrDefault(who, Map.of()), silent.contains(who)));
        out.addAll(things);
        for (Kind k : new Kind[] {Kind.WORDS, Kind.TEXT, Kind.SOUND, Kind.SKY, Kind.SCREEN, Kind.CHOICE, Kind.STORY, Kind.WORLD})
            if (plain.containsKey(k) || k == Kind.WORDS) out.add(plain(k, plain, into, off));
        return out;
    }

    private static Map<Kind, List<Item>> of(Map<String, Map<Kind, List<Item>>> bodies, String who) {
        return bodies.computeIfAbsent(who, x -> new LinkedHashMap<>());
    }

    private static Row plain(
            Kind k, Map<Kind, List<Item>> items, Map<Kind, Integer> into, Map<Kind, Boolean> off) {
        String name = I18n.get("mce.editor.cut.row." + k.name().toLowerCase(java.util.Locale.ROOT));
        return new Row(k, "", name, into.getOrDefault(k, -1), off.containsKey(k), items.getOrDefault(k, List.of()));
    }

    private void body(
            List<Row> out, String who, Map<Kind, List<Item>> parts, Map<Kind, Integer> tracks, boolean muted) {
        boolean wide = open.contains(who);
        List<Item> all = new ArrayList<>();
        parts.values().forEach(all::addAll);
        out.add(new Row(
                Kind.BODY, who, Script.who(tree, who), tracks.getOrDefault(Kind.MOVE, -1), muted, wide ? List.of() : all));
        if (!wide) return;
        for (Kind k : new Kind[] {Kind.MOVE, Kind.ANIM, Kind.POSE, Kind.DEEDS}) {
            if (!parts.containsKey(k)) continue;
            String name = I18n.get("mce.editor.cut.row." + k.name().toLowerCase(java.util.Locale.ROOT));
            out.add(new Row(k, who, name, tracks.getOrDefault(k, -1), muted, parts.get(k)));
        }
    }

    private List<Item> items(int track, String type) {
        List<Item> out = new ArrayList<>();
        int n = SceneKeys.keys(tree.doc, track).size();
        for (int i = 0; i < n; i++) {
            JsonObject k = SceneKeys.key(tree.doc, track, i);
            int from = Shots.time(k), till = from + SceneKeys.length(k);
            if (type.equals("anim")) {
                int next = i + 1 < n ? Shots.time(SceneKeys.key(tree.doc, track, i + 1)) : SceneKeys.duration(tree.doc);
                till = text(k, "anim").equals("mce:none") ? from : next;
            } else if (type.equals("camera")) till = from;
            else if (type.equals("audio")) till = SoundWaves.till(k);
            out.add(new Item(track, i, k, type, from, till, words(type, k)));
        }
        return out;
    }

    /** Without the name at the beginning: the line is in the row of that very person. */
    private String bare(String words, String who) {
        String name = who.isEmpty() ? "" : Script.who(tree, who) + ": ";
        return !name.isEmpty() && words.startsWith(name) ? words.substring(name.length()) : words;
    }

    private String words(String type, JsonObject k) {
        return switch (type) {
            case "subtitle", "text" -> tree.text.getOrDefault(text(k, "text"), "");
            case "anim" ->
                text(k, "anim").equals("mce:none")
                        ? I18n.get("mce.editor.cut.freely")
                        : Called.brief("animation", text(k, "anim"));
            case "audio" -> Called.brief("sound", text(k, "sound"));
            case "sky" -> EditorText.value("look", k.has("look") ? text(k, "look") : "usual");
            case "event", "world" -> bare(Script.event(tree, k), text(k, "actor"));
            default -> "";
        };
    }
}
