package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** The lines about actions inside a key (D77): what the story does then, each action with its own fields. */
final class KeyLines {
    /** The name of an action with a cross to take it away; a list of actions; one more action. */
    static final String HEAD = "#head", LIST = "#list", ADD = "#add", MORE = "more", ALL = "#all";
    /** A way through points: walked, not written. */
    static final String WAY = "#way", OWN = "#own";
    /** To the block that a movement leans on. */
    static final String BLOCK = "#block";

    private static final Set<String> LISTS =
            Set.of("do", "then", "else", "right", "wrong", "found", "solved", "won", "lost", "caught");
    private static final int DEEPEST = 3;

    /** The line about where the camera is; it stands for {@link #VIEWED}. */
    static final String VIEW = "view";

    private static final Set<String> VIEWED = Set.of("perspective", "follow");

    private KeyLines() {}

    /** The fields of the key itself; returns those that can be added. {@code lamp} is its light or null. */
    static List<Piece> own(
            List<KeyLine> lines, DocTree tree, JsonObject key, String path, String kind, JsonObject lamp) {
        JsonObject bare = new JsonObject();
        if (key.has("action")) bare.add("action", key.get("action"));
        List<Piece> may = Pieces.fields(tree, new DocTree.Row(path, 0, bare, null, null, 0));
        boolean camera = kind.equals("camera");
        if (camera) lines.add(of(path, VIEW, new JsonPrimitive(CameraView.of(key)), true, false, key));
        List<String> order = may.stream().map(Piece::name).toList(); // the same place in the list for all keys
        var fields = new ArrayList<>(key.entrySet());
        fields.sort(Comparator.comparingInt(e -> order.indexOf(e.getKey())));
        for (var e : fields) {
            boolean eyes = CameraView.of(key).startsWith("eyes") && e.getKey().equals("target");
            if (camera && (eyes || VIEWED.contains(e.getKey()))) continue;
            if (kind.equals("prop") && LampFields.timed(e.getKey()) && lamp != null) continue; // below
            boolean extra = may.stream().anyMatch(p -> p.name().equals(e.getKey()));
            if (!KeyLine.shown(e.getKey(), e.getValue())) continue;
            lines.add(of(path, e.getKey(), e.getValue(), true, extra, key));
            own(lines, tree, lines.getLast());
            if (kind.equals("anim") && e.getKey().equals("anim") && LeanKeys.touch(key).isPresent())
                lines.add(of(path, BLOCK, new JsonPrimitive(""), false, false, key));
        }
        if (lamp != null)
            for (String n : LampFields.names()) {
                JsonObject of = LampFields.timed(n) ? key : lamp;
                lines.add(of(path, n, LampFields.now(tree, path, lamp, n), of.has(n), of.has(n), of));
            }
        List<Piece> more = may.stream()
                .filter(p -> !key.has(p.name())
                        && ControlPieces.fits(key, p.name())
                        && !(kind.equals("prop") && LampFields.timed(p.name()))
                        && !(camera && VIEWED.contains(p.name())))
                .filter(p -> KeyLine.shown(p.name(), JsonParser.parseString(p.json())))
                .toList();
        if (!more.isEmpty()) lines.add(of(path, MORE, new JsonPrimitive(""), false, false, key));
        return more;
    }

    private static KeyLine of(String path, String name, JsonElement v, boolean there, boolean extra, JsonObject of) {
        return new KeyLine(name, v, there, extra, of, path, 0);
    }

    /** Under a field that names a movement or an effect: change it. */
    private static void own(List<KeyLine> out, DocTree tree, KeyLine l) {
        if (OwnCopy.offered(tree, new DocTree.Row(l.path() + "." + l.name(), 1, l.value(), l.of(), l.name(), -1)))
            out.add(new KeyLine(OWN, new JsonPrimitive(l.name()), false, false, l.of(), l.path(), l.depth()));
    }

    static void actions(List<KeyLine> out, DocTree tree, JsonObject owner, String path, int depth) {
        for (var e : owner.entrySet()) {
            boolean items = ActionPieces.ITEMS.containsKey(e.getKey());
            boolean actions =
                    (items || LISTS.contains(e.getKey())) && e.getValue().isJsonArray();
            if (!actions || depth > DEEPEST) continue;
            JsonArray list = e.getValue().getAsJsonArray();
            String at = path + "." + e.getKey();
            JsonPrimitive name = new JsonPrimitive(e.getKey());
            if (depth > 0) out.add(new KeyLine(LIST, name, true, false, owner, path, depth));
            for (int i = 0; i < list.size(); i++) {
                JsonObject o = list.get(i).getAsJsonObject();
                String mine = at + "[" + i + "]";
                out.add(new KeyLine(HEAD, name, true, true, o, mine, depth));
                fields(out, tree, o, mine, depth);
                actions(out, tree, o, mine, depth + 1);
            }
            out.add(new KeyLine(ADD, name, false, false, owner, path, depth));
        }
    }

    private static void fields(List<KeyLine> out, DocTree tree, JsonObject o, String path, int depth) {
        List<Piece> may = may(tree, o, path);
        for (var e : o.entrySet()) {
            String n = e.getKey();
            if (n.equals("path")) out.add(new KeyLine(WAY, new JsonPrimitive(n), true, false, o, path, depth));
            if (n.equals("type") || !line(e.getValue())) continue;
            boolean extra = may.stream().anyMatch(p -> p.name().equals(n));
            out.add(new KeyLine(n, e.getValue(), true, extra, o, path, depth));
        }
        if (!offered(tree, o, path).isEmpty())
            out.add(new KeyLine(MORE, new JsonPrimitive(""), false, false, o, path, depth));
    }

    /** All fields an action of this kind can have. */
    static List<Piece> may(DocTree tree, JsonObject o, String path) {
        JsonObject bare = new JsonObject();
        for (String k : new String[] {"action", "type"}) if (o.has(k)) bare.add(k, o.get(k));
        return Pieces.fields(tree, new DocTree.Row(path, 0, bare, null, null, 0));
    }

    /** Those it does not have yet: values, and lists of actions. */
    static List<Piece> offered(DocTree tree, JsonObject o, String path) {
        return may(tree, o, path).stream()
                .filter(p -> !o.has(p.name()))
                .filter(p -> LISTS.contains(p.name())
                        || ActionPieces.ITEMS.containsKey(p.name())
                        || line(JsonParser.parseString(p.json())))
                .toList();
    }

    private static boolean line(JsonElement v) {
        return v.isJsonPrimitive() || DocTree.numbers(v);
    }

    static void remove(KeyLine head, JsonObject key) {
        JsonArray list = holder(key, head.of());
        if (list != null) list.remove(head.of());
    }

    /** The list an action is in. */
    private static JsonArray holder(JsonObject in, JsonObject action) {
        for (var e : in.entrySet()) {
            if (!e.getValue().isJsonArray()) continue;
            JsonArray a = e.getValue().getAsJsonArray();
            for (JsonElement x : a) {
                if (x == action) return a;
                JsonArray deeper = x.isJsonObject() ? holder(x.getAsJsonObject(), action) : null;
                if (deeper != null) return deeper;
            }
        }
        return null;
    }

    /** The first action with a place of its own, to show it in the picture; or null. */
    static JsonObject placed(JsonObject key) {
        if (key == null || !key.has("do") || !key.get("do").isJsonArray()) return null;
        for (JsonElement e : key.getAsJsonArray("do")) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("pos") && !o.has("anchor")) return o;
        }
        return null;
    }
}
