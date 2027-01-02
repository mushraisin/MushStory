package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.resources.language.I18n;

/**
 * A document, or one part of it, as the lines of a form (D53): names in plain words, only what is set,
 * and after each part a line that offers the rest. What only the engine needs is left out.
 */
final class Form {
    enum Sort {
        /** A value. */
        FIELD,
        /** A part with lines of its own. */
        HEAD,
        /** One of a list: a node, an action, a goal. */
        PIECE,
        /** A condition, said as a sentence. */
        IF,
        /** The condition is turned round. */
        NOT,
        /** One of the conditions is enough. */
        ANY,
        /** Where something happens, in words; the numbers are folded under it (D142). */
        SPOT,
        /** Where a character stands in this world; it is not in the file (D146). */
        STANDS,
        /** One of the main things that is not set yet (D146). */
        OFFER,
        /** Which of a few kinds something is: a box or a ball, a player or a model. */
        KIND,
        /** Offers the fields that are not set. */
        MORE,
        /** Offers one more of a list. */
        ADD,
        /** Offers one more condition. */
        AND,
        /** Offers another condition instead of this one. */
        SWAP
    }

    /** {@code extra}: may be taken away. */
    record Line(Sort sort, DocTree.Row row, String label, int depth, boolean extra) {}

    /** The body of a character, or of one of its other looks. */
    static final String MODEL = "(.*]\\.)?model";

    private static final Pattern STEP = Pattern.compile("([^.\\[\\]]+)|\\[(\\d+)]");
    /** Told by the head of the part, or by nobody. */
    private static final Set<String> TOLD = Set.of("type", "kind", "fn", "id", "schemaVersion", "editor");

    /** Of a story; the defaults are right for everything made in the editor. */
    private static final Set<String> ENGINE = Set.of("mce", "defaultLocale", "curves");

    private final DocTree tree;
    private final List<Line> out = new ArrayList<>();

    private Set<String> only;
    private String root = "";

    private Form(DocTree tree) {
        this.tree = tree;
    }

    /** The lines of the part at {@code root}, "" for the whole document. */
    static List<Line> of(DocTree tree, String root) {
        return of(tree, root, null);
    }

    /** @param only the fields of this part that are wanted, null for all of them */
    static List<Line> of(DocTree tree, String root, Set<String> only) {
        Form f = new Form(tree);
        f.only = only;
        f.root = root;
        DocTree.Row r = row(tree, root);
        if (r != null && !r.container()) f.add(Sort.FIELD, r, FormWords.field("doc:" + tree.kind, r.path().startsWith("members[") ? "npc" : "text"), 0, false); // a page of a note
        else if (r != null) f.inside(r, 0);
        return f.out;
    }

    /** The line of the document at a path, or null when there is none. */
    static DocTree.Row row(DocTree tree, String path) {
        if (path.isEmpty()) return tree.root();
        JsonElement at = tree.doc, parent = null;
        String key = null;
        int index = -1;
        Matcher m = STEP.matcher(path);
        while (m.find()) {
            parent = at;
            key = m.group(1);
            index = key == null ? Integer.parseInt(m.group(2)) : -1;
            if (key != null) at = at.isJsonObject() ? at.getAsJsonObject().get(key) : null;
            else
                at = at.isJsonArray() && index < at.getAsJsonArray().size()
                        ? at.getAsJsonArray().get(index)
                        : null;
            if (at == null) return null;
        }
        return new DocTree.Row(path, 0, at, parent, key, index);
    }

    private static DocTree.Row in(DocTree.Row r, String key) {
        String path = r.path().isEmpty() ? key : r.path() + "." + key;
        return new DocTree.Row(path, 0, r.value().getAsJsonObject().get(key), r.value(), key, -1);
    }

    private static DocTree.Row in(DocTree.Row r, int i) {
        return new DocTree.Row(
                r.path() + "[" + i + "]", 0, r.value().getAsJsonArray().get(i), r.value(), null, i);
    }

    private void add(Sort sort, DocTree.Row r, String label, int depth, boolean extra) {
        out.add(new Line(sort, r, label, depth, extra));
    }

    private boolean open(DocTree.Row r) {
        return !tree.collapsed.contains(r.path());
    }

    /** Ids of variables are their names, of a function they say what it asks about; others only link parts. */
    private boolean told(DocTree.Row r, String key) {
        if (tree.kind.equals("project") && r.path().isEmpty() && ENGINE.contains(key)) return true;
        if (r.path().matches(MODEL) && key.equals("face")) return true; // it has a window of its own
        if (!TOLD.contains(key)) return false;
        if (key.equals("kind") && Suggest.chosen(tree, in(r, key))) return false; // it can be changed
        boolean variable = tree.kind.equals("variables");
        return !(variable && (key.equals("type") || key.equals("id"))
                || key.equals("id") && r.value().getAsJsonObject().has("fn"));
    }

    private void inside(DocTree.Row r, int depth) {
        JsonObject o = r.value().getAsJsonObject();
        String context = Pieces.context(tree, r.path(), o);
        if (kinds(r) != null) add(Sort.KIND, r, FormWords.field(r.path(), "kind"), depth, false);
        if (r.path().equals("shape")) {
            DocTree.Row shape = in(r, kind(r));
            for (String k : shape.value().getAsJsonObject().keySet()) entry(in(shape, k), context, depth);
            return;
        }
        boolean event = o.has("shape") && o.get("shape").isJsonObject(); // or an action with a place
        boolean some = only != null && r.path().equals(root);
        for (String k : FormOrder.of(context, o, Offers.of(tree, r, context))) {
            if (some && !only.contains(k)) continue;
            if (k.equals(Offers.STANDS)) add(Sort.STANDS, in(r, k), I18n.get("mce.editor.stands"), depth, false);
            else if (!o.has(k)) add(Sort.OFFER, in(r, k), FormWords.field(context, k), depth, false);
            else if (event && k.equals("shape")) spot(in(r, k), context, depth);
            else if (!told(r, k) && !(event && k.equals("anchor"))) entry(in(r, k), context, depth);
        }
        if (some && !root.isEmpty()) { // a question is about these: also what is not set has its line
            for (Piece p : Pieces.fields(tree, r))
                if (only.contains(p.name()) && !p.json().startsWith("[{")) add(Sort.OFFER, in(r, p.name()), FormWords.field(context, p.name()), depth, false);
        } else if (Pieces.fields(tree, r).stream().anyMatch(p -> !some || only.contains(p.name()))) add(Sort.MORE, r, I18n.get("mce.editor.key.more"), depth, false);
    }

    /** The block or the place of an event; its corners and what they are counted from only for who unfolds them. */
    private void spot(DocTree.Row r, String context, int depth) {
        add(
                Sort.SPOT,
                r,
                I18n.get("mce.editor.spot." + (Spots.block(r.parent().getAsJsonObject()) ? "block" : "place")),
                depth,
                !r.path().equals("shape") || !TriggerPieces.placed(tree.doc));
        if (!r.path().equals("shape") || !open(r)) return;
        inside(r, depth + 1);
        DocTree.Row root = tree.root();
        if (tree.doc.has("anchor")) entry(in(root, "anchor"), context, depth + 1);
    }

    private void entry(DocTree.Row r, String context, int depth) {
        String label = FormWords.field(context, r.key(), r.parent());
        boolean extra = Pieces.optional(context, r.key())
                && !(tree.kind.equals("trigger") && r.path().equals("when")); // an event always has its moment
        if (Conditions.field(r.key(), r.value())) {
            condition(r, label, depth, extra);
        } else if (!r.container()) {
            add(Sort.FIELD, r, label, depth, extra);
        } else {
            add(Sort.HEAD, r, label, depth, extra);
            if (!open(r)) return;
            if (r.value().isJsonObject()) inside(r, depth + 1);
            else list(r, depth + 1);
        }
    }

    private void list(DocTree.Row r, int depth) {
        JsonArray a = r.value().getAsJsonArray();
        for (int i = 0; i < a.size(); i++) {
            DocTree.Row one = in(r, i);
            if (!a.get(i).isJsonObject()) {
                add(Sort.FIELD, one, String.valueOf(i + 1), depth, true);
                continue;
            }
            JsonObject o = a.get(i).getAsJsonObject();
            String context = Pieces.context(tree, one.path(), o);
            if (context.equals("track")) context = "track:" + o.get("type").getAsString();
            boolean named = o.has("kind") && Suggest.chosen(tree, in(one, "kind"));
            String label = context.equals("harm") && o.has("by")
                    ? Called.brief("harm", o.get("by").getAsString())
                    : named ? EditorText.value("kind", o.get("kind").getAsString()) : FormWords.piece(context, o, i);
            if (context.matches("place|contact") && o.has("name")) { // several alike are told apart by name
                String called = tree.editText(in(one, "name"));
                if (!called.isBlank() && !called.equals("...")) label = called;
            }
            String own = GrowPieces.label(tree, one, context);
            add(Sort.PIECE, one, own == null ? label : own, depth, true);
            if (open(one)) inside(one, depth + 1);
        }
        add(Sort.ADD, r, FormWords.add(r.key()), depth, false);
    }

    // --- conditions ---

    private void condition(DocTree.Row r, String label, int depth, boolean extra) {
        add(Sort.IF, r, label, depth, extra);
        if (!open(r)) return;
        DocTree.Row in = Conditions.turned(r.value()) ? in(r, "not") : r;
        String group = Conditions.group(in.value());
        if (group != null) {
            add(Sort.ANY, in, I18n.get("mce.editor.if.one"), depth + 1, false);
            DocTree.Row all = in(in, group);
            for (int i = 0; i < all.value().getAsJsonArray().size(); i++)
                condition(in(all, i), String.valueOf(i + 1), depth + 1, true);
        } else if (in.value().isJsonObject()) {
            leaf(in, depth + 1);
            add(Sort.NOT, r, I18n.get("mce.editor.if.turn"), depth + 1, false);
            add(Sort.SWAP, r, I18n.get("mce.editor.if.swap"), depth + 1, false);
        }
        add(Sort.AND, r, I18n.get("mce.editor.if.more"), depth + 1, false);
    }

    private void leaf(DocTree.Row r, int depth) {
        if (!r.value().getAsJsonObject().has("args")) {
            inside(r, depth);
            return;
        }
        DocTree.Row args = in(r, "args"), first = in(args, 0);
        if (first.value().isJsonObject()) inside(first, depth);
        else add(Sort.FIELD, first, FormWords.field("if", "value"), depth, false);
        boolean state = first.value() instanceof JsonObject f
                && DialogueGraph.text(f, "fn").equals("quest_state");
        if (!state || !r.value().getAsJsonObject().get("op").getAsString().equals("=="))
            add(Sort.FIELD, in(r, "op"), FormWords.field("if", "op"), depth, false);
        for (int i = 1; i < args.value().getAsJsonArray().size(); i++)
            add(Sort.FIELD, in(args, i), FormWords.field("if", state ? "state" : "value"), depth, false);
    }

    /** Words of the story. */
    static boolean wordy(Line l) {
        return l.sort() == Sort.FIELD && DocTree.isTextKey(l.row().value());
    }

    static boolean flag(Line l) {
        JsonElement v = l.row().value();
        return v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean();
    }

    /** The next line that is written by hand, or null. */
    static String after(List<Line> lines, String from, java.util.function.Predicate<DocTree.Row> written) {
        boolean past = false;
        for (Line l : lines) {
            if (past && l.sort() == Sort.FIELD && !flag(l) && written.test(l.row()))
                return l.row().path();
            past |= l.row().path().equals(from);
        }
        return null;
    }

    /** The line written by hand before this one, or null. */
    static String before(List<Line> lines, String from, java.util.function.Predicate<DocTree.Row> written) {
        String out = null;
        for (Line l : lines) {
            if (l.row().path().equals(from)) return out;
            if (l.sort() == Sort.FIELD && !flag(l) && written.test(l.row()))
                out = l.row().path();
        }
        return null;
    }

    // --- kinds ---

    /** What a story or a chapter begins with. */
    static final String STORY_REF = "start|chapters\\[\\d+]\\.entry";

    /** What a part may be instead, or null when it is always the same. */
    static List<String> kinds(DocTree.Row r) {
        if (r.path().equals("shape")) return List.of("sphere", "box");
        if (r.path().matches(MODEL)) return List.of("player", "geckolib");
        if (r.path().matches(STORY_REF)) return List.of("scene", "dialogue", "quest");
        return null;
    }

    /** What the words for the kinds go by. */
    static String kindOf(DocTree.Row r) {
        return r.path().equals("shape") ? "zone" : "kind";
    }

    static String kind(DocTree.Row r) {
        JsonObject o = r.value().getAsJsonObject();
        return r.path().equals("shape") || r.path().matches(STORY_REF)
                ? o.keySet().iterator().next()
                : o.get("kind").getAsString();
    }
}
