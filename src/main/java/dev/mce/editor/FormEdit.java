package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** What a form does to its document (D53): new fields and parts, conditions, picked and written values. */
final class FormEdit {
    /** Stands in a list for a document that does not exist yet. */
    static final String NEW = "+";

    private static final String POINT = "+point";

    private static final Set<String> MADE = Set.of("npc", "dialogue", "quest", "scene", "note", "realm", "role", "folk", "panel", "animation", "effect");
    private static final Pattern OF_MANY = Pattern.compile("(.*)\\.(all|any)\\[(\\d+)]");

    private final DocTree tree;
    private final Suggest.Known known;

    FormEdit(DocTree tree, Suggest.Known known) {
        this.tree = tree;
        this.known = known;
    }

    private static String under(DocTree.Row r, String key) {
        return r.path().isEmpty() ? key : r.path() + "." + key;
    }

    /** The part as it is now: what was drawn may be older than the document. */
    private DocTree.Row now(DocTree.Row r) {
        DocTree.Row now = Form.row(tree, r.path());
        if (now != null || r.key() == null) return now;
        String path = r.path(); // offered, and not in the document yet (D146)
        DocTree.Row of = Form.row(tree, path.contains(".") ? path.substring(0, path.lastIndexOf('.')) : "");
        return new DocTree.Row(path, 0, new JsonPrimitive(""), of.value(), r.key(), -1);
    }

    /** One of the main things that is not set: chosen from a list at once, or put in to be filled in. */
    void offer(DocTree.Row r, Consumer<DocTree.Row> ask, Consumer<String> then) {
        DocTree.Row now = now(r);
        DocTree.Row of = new DocTree.Row(
                r.path().contains(".") ? r.path().substring(0, r.path().lastIndexOf('.')) : "", 0, now.parent(), null, null, -1);
        Piece p = Pieces.fields(tree, of).stream()
                .filter(x -> x.name().equals(r.key()))
                .findFirst()
                .orElseThrow();
        if (Offers.chosen(p)) ask.accept(now);
        else put(of, p, then);
    }

    /** Offers the fields that are not set; a condition is asked for in a second list. */
    void more(EditorSession session, SuggestBox box, DocTree.Row r, Set<String> only, Consumer<String> then) {
        String context = Pieces.context(tree, r.path(), r.value().getAsJsonObject());
        List<Piece> all = Pieces.fields(tree, r).stream()
                .filter(p -> only == null || only.contains(p.name()))
                .toList();
        List<Suggest.Option> options = all.stream()
                .map(Piece::name)
                .distinct()
                .map(n -> new Suggest.Option(n, FormWords.field(context, n)))
                .toList();
        box.open(options, o -> {
            List<Piece> of =
                    all.stream().filter(p -> p.name().equals(o.value())).toList();
            if (ConditionPieces.is(of.get(0)))
                box.which(of, p -> {
                    put(r, p, then);
                    where(session, under(r, p.name()));
                });
            else if (of.size() > 1) box.open(asked(of), c -> put(r, of.get(asked(of).indexOf(c)), then));
            else put(r, of.get(0), then);
        });
    }

    /** Pieces are told apart by their own words. */
    static List<Suggest.Option> asked(List<Piece> of) {
        return of.stream()
                .map(p -> new Suggest.Option(p.label(), EditorText.option(p).label()))
                .toList();
    }

    private void put(DocTree.Row r, Piece p, Consumer<String> then) {
        tree.put(now(r), p.name(), Pieces.make(p, tree, known, null));
        then.accept(under(r, p.name()));
    }

    /** Which of a few kinds a part is. */
    void kind(SuggestBox box, DocTree.Row r) {
        List<Suggest.Option> all =
                Form.kinds(r).stream().map(k -> new Suggest.Option(k, "")).toList();
        box.open(EditorText.named(Form.kindOf(r), all), o -> {
            if (!o.value().equals(Form.kind(r))) tree.replace(r, PartTurn.turned(r, o.value()));
        });
    }

    /** One more of a list. Of one kind it comes at once, of many it is asked which. */
    void add(EditorSession session, SuggestBox box, DocTree.Row r, Consumer<String> then) {
        List<Piece> all = Pieces.elements(tree, r.path());
        if (r.path().matches("(.*\\.)?(path|points)")) { // by hand, or by walking there
            List<Suggest.Option> how = List.of(
                    new Suggest.Option("walk", I18n.get("mce.editor.way.walk")),
                    new Suggest.Option("point", I18n.get("mce.editor.way.point")));
            box.open(how, o -> {
                if (o.value().equals("walk")) walk(session, r, then);
                else {
                    tree.append(now(r));
                    then.accept(
                            r.path() + "[" + (now(r).value().getAsJsonArray().size() - 1) + "]");
                }
            });
            return;
        }
        if (r.path().matches("(.*\\.)?(steps|day)")
                && (r.path().endsWith("day")
                        || here(session, r.parent().getAsJsonObject()))) { // shown in the world, or by hand
            List<Suggest.Option> how = new ArrayList<>(asked(all));
            how.add(0, new Suggest.Option(POINT, I18n.get("mce.editor.point.steps")));
            box.open(how, o -> {
                if (o.value().equals(POINT)) steps(session, r, then);
                else element(r, all.get(how.indexOf(o) - 1), then);
            });
            return;
        }
        if (all.isEmpty()) {
            tree.append(now(r));
            then.accept(r.path() + "[" + (now(r).value().getAsJsonArray().size() - 1) + "]");
        } else if (all.size() == 1) {
            element(r, all.get(0), then);
        } else if (ConditionPieces.is(all.get(0))) { // the ways of a branch
            box.which(all, p -> {
                element(r, p, then);
                where(session, r.path() + "[" + (now(r).value().getAsJsonArray().size() - 1) + "].if");
            });
        } else {
            List<Suggest.Option> options = asked(all);
            box.open(options, o -> element(r, all.get(options.indexOf(o)), then));
        }
    }

    private void walk(EditorSession session, DocTree.Row r, Consumer<String> then) {
        Minecraft mc = Minecraft.getInstance();
        JsonObject of = r.parent().isJsonObject() ? r.parent().getAsJsonObject() : tree.doc;
        var frame = of.has("anchor")
                ? session.known.place(of.get("anchor").getAsString(), mc.level).orElse(null)
                : null;
        session.way.start(mc.screen, frame, points -> {
            tree.replace(now(r), points);
            then.accept(r.path());
        });
    }

    /** The steps, or the hours of a day, are shown one after another in the world. */
    private void steps(EditorSession session, DocTree.Row r, Consumer<String> then) {
        boolean day = r.path().endsWith("day");
        JsonArray had = r.value().getAsJsonArray();
        session.point.start(Minecraft.getInstance().screen, true, true, had, marks -> {
            JsonArray list = now(r).value().getAsJsonArray().deepCopy();
            for (PointOut.Mark m : marks) {
                JsonObject step = new JsonObject();
                if (day) step.addProperty("at", Math.min(23, 8 + list.size() * 2));
                if (day && !list.isEmpty()) { // all hours are counted from the same place
                    JsonObject before = list.get(list.size() - 1).getAsJsonObject();
                    if (before.has("anchor") && here(session, before)) step.add("anchor", before.get("anchor"));
                }
                var frame = frame(session, tree, day ? step : r.parent().getAsJsonObject());
                PointOut.step(frame, m).entrySet().forEach(e -> step.add(e.getKey(), e.getValue()));
                list.add(step);
            }
            tree.replace(now(r), list);
            then.accept(r.path());
        });
        for (int i = 0; i < had.size(); i++) {
            JsonObject step = had.get(i).getAsJsonObject(),
                    of = day ? step : r.parent().getAsJsonObject();
            if (!of.has("anchor")) continue;
            int n = i + 1;
            session.known
                    .place(of.get("anchor").getAsString(), Minecraft.getInstance().level)
                    .ifPresent(f -> session.point.had(f, step, n));
        }
    }

    /** Not when what it is counted from stands in another dimension: it would be moved here. */
    private static boolean here(EditorSession session, JsonObject of) {
        if (!of.has("anchor")) return true;
        String name = of.get("anchor").getAsString();
        return !session.known.has("anchor", name)
                || session.known.place(name, Minecraft.getInstance().level).isPresent();
    }

    /** Whose anchor a place is counted from: its own, or that of the errand around the step. */
    private JsonObject owner(DocTree.Row r) {
        return r.path().contains("steps[")
                ? Form.row(tree, r.path().replaceAll("\\.?steps\\[\\d+]\\.pos$", ""))
                        .value()
                        .getAsJsonObject()
                : r.parent().getAsJsonObject();
    }

    /** What the places of {@code of} are counted from; a new place here when there is none. */
    static AnchorFrame frame(EditorSession session, DocTree tree, JsonObject of) {
        var level = Minecraft.getInstance().level;
        String name = of.has("anchor") ? of.get("anchor").getAsString() : PlaceBox.near(session.known, tree);
        if (session.known.place(name, level).isEmpty()) session.known.anchor(name);
        if (!of.has("anchor")) of.addProperty("anchor", name);
        return session.known.place(name, level).orElseThrow();
    }

    /** Of a place it is asked how to say it; others are written at once. */
    boolean placed(EditorSession session, SuggestBox box, DocTree.Row r, List<Suggest.Option> all, Runnable write) {
        if (!"pos".equals(r.key()) || tree.kind.equals("scene") || !here(session, owner(r))) return false;
        List<Suggest.Option> how = new ArrayList<>(all);
        how.add(0, new Suggest.Option(POINT, I18n.get("mce.editor.point.place")));
        how.add(new Suggest.Option(NEW, I18n.get("mce.editor.point.write")));
        box.open(how, o -> {
            if (o.value().equals(POINT)) point(session, r);
            else if (o.value().equals(NEW)) write.run();
            else choose(r, o.value());
        });
        return true;
    }

    /** One place, shown in the world; with what is done there, where this is asked. */
    private void point(EditorSession session, DocTree.Row r) {
        if (SpotEdit.asks(r.parent())) {
            where(session, r.path().replaceAll("\\.pos$", ""));
            return;
        }
        boolean acts = r.path().matches(".*(steps|day)\\[\\d+]\\.pos");
        session.point.start(Minecraft.getInstance().screen, false, acts, new JsonArray(), marks -> {
            PointOut.Mark m = marks.get(0);
            tree.replace(now(r), PointOut.local(frame(session, tree, owner(r)), m.at()));
            if (acts) now(r).parent().getAsJsonObject().addProperty("how", m.how().id);
        });
    }

    void element(DocTree.Row r, Piece p, Consumer<String> then) {
        JsonArray list = now(r).value().getAsJsonArray();
        JsonElement made = Pieces.make(p, tree, known, list);
        int i = r.path().equals("nodes") ? tree.addNode(made.getAsJsonObject(), null) : tree.add(now(r), made);
        then.accept(r.path() + "[" + i + "]");
    }

    /** A value that was played or drawn. */
    void make(DocTree.Row r, JsonArray value) {
        tree.replace(now(r), value);
    }

    /** What is done to a condition with one of the lines under it. */
    void condition(Form.Sort how, EditorSession session, SuggestBox box, DocTree.Row r, Consumer<String> then) {
        switch (how) {
            case NOT -> tree.replace(r, Conditions.turn(r.value()));
            case ANY -> tree.replace(r, Conditions.enough(r.value(), "all".equals(Conditions.group(r.value()))));
            case AND -> and(session, box, r, then);
            default -> swap(session, box, r, then);
        }
    }

    /** One more condition beside {@code r}. */
    private void and(EditorSession session, SuggestBox box, DocTree.Row r, Consumer<String> then) {
        box.which(Pieces.CONDITIONS, p -> {
            JsonElement more = Pieces.make(p, tree, known, null);
            tree.replace(now(r), Conditions.and(now(r).value().deepCopy(), more));
            JsonElement in = now(r).value();
            String path = r.path() + "." + Conditions.group(in) + "["
                    + (Conditions.parts(in).size() - 1) + "]";
            then.accept(path);
            where(session, path);
        });
    }

    /** Another condition instead of this one (D178). */
    private void swap(EditorSession session, SuggestBox box, DocTree.Row r, Consumer<String> then) {
        box.which(Pieces.CONDITIONS, p -> {
            tree.replace(now(r), Pieces.make(p, tree, known, null));
            then.accept(r.path());
            where(session, r.path());
        });
    }

    /** What is asked about a place: the author shows the place at once; without a click it stays for later. */
    private void where(EditorSession session, String path) {
        DocTree.Row r = Form.row(tree, path);
        if (r != null && SpotEdit.asks(r.value()))
            new SpotEdit(session, tree).where(r.value().getAsJsonObject(), () -> {});
    }

    void remove(DocTree.Row r) {
        Matcher m = OF_MANY.matcher(r.path());
        if (m.matches()) {
            DocTree.Row group = Form.row(tree, m.group(1));
            tree.replace(group, Conditions.without(group.value().deepCopy(), Integer.parseInt(m.group(3))));
        } else {
            tree.remove(r);
        }
    }

    // --- values ---

    List<Suggest.Option> values(EditorSession session, DocTree.Row r) {
        List<Suggest.Option> out = new ArrayList<>(HerePlaces.values(session, tree, r));
        if (Suggest.source(tree, r).equals("variable") && out.isEmpty())
            out.add(new Suggest.Option(
                    FormEdit.NEW + tree.ns + ":my_flag", I18n.get("mce.editor.new_variable", "my_flag")));
        if (MADE.contains(Suggest.source(tree, r)) && r.value().isJsonPrimitive()) {
            out.sort(java.util.Comparator.comparing(o -> !o.value().startsWith(tree.ns + ":"))); // of this story first
            out.add(0, new Suggest.Option(NEW, "+ " + I18n.get("mce.editor.new_one." + Suggest.source(tree, r))));
        }
        if (Suggest.source(tree, r).equals("npc") && WhoPick.near(out)) out.add(0, new Suggest.Option(POINT, I18n.get("mce.editor.point.npc")));
        PlaceBox.offer(tree, r, out);
        return out;
    }

    /** A piece of the world becomes a file of the story: its corners are marked in the world. */
    void place(EditorSession session, DocTree.Row r) {
        session.box.start(
                Minecraft.getInstance().screen, tree, r.parent().getAsJsonObject(), id -> tree.set(now(r), id));
    }

    /** A document that does not exist yet: a free name, and its editor right away. */
    void fresh(DocTree.Row r, Consumer<Suggest.Link> follow) {
        String kind = Suggest.source(tree, r), own = tree.id.substring(tree.id.indexOf(':') + 1);
        String base = tree.ns + ":" + own + (kind.equals(tree.kind) ? "" : "_" + kind), id = base;
        for (int n = 2; taken(kind, id); n++) id = base + "_" + n;
        tree.set(now(r), id);
        follow.accept(new Suggest.Link(kind, id));
    }

    /** Something of the list was taken; what does not exist yet is made. */
    void chosen(EditorSession session, DocTree.Row r, Suggest.Option o, Consumer<Suggest.Link> follow) {
        if (o.value().equals(NEW) && Suggest.source(tree, r).equals("build")) place(session, r);
        else if (o.value().equals(NEW)) fresh(r, follow);
        else if (o.value().equals(POINT)) session.who.start(EditorText.named("npc", session.known.of("npc")), id -> choose(r, id));
        else choose(r, NewVariable.take(o.value(), NewVariable.type(tree, r), session.known));
    }

    private boolean taken(String kind, String id) {
        return kind.equals(tree.kind) && id.equals(tree.id)
                || known.of(kind).stream().anyMatch(o -> o.value().equals(id));
    }

    void choose(DocTree.Row r, String value) {
        tree.set(now(r), value);
        if (Suggest.source(tree, r).equals("variable")) fit(now(r), value);
    }

    /** What a variable is set to or compared with is of its type. */
    private void fit(DocTree.Row r, String variable) {
        if (!r.parent().isJsonObject()) return;
        JsonObject o = r.parent().getAsJsonObject();
        if (!o.has("value") || !o.get("value").isJsonPrimitive()) return;
        String type = known.of("variable").stream()
                .filter(v -> v.value().equals(variable))
                .map(Suggest.Option::label)
                .findFirst()
                .orElse("");
        JsonPrimitive v = o.getAsJsonPrimitive("value");
        if (type.equals("bool") && !v.isBoolean()) o.addProperty("value", true);
        if (type.matches("int|float") && !v.isNumber()) o.addProperty("value", 1);
        if (type.matches("string|enum") && !v.isString()) o.addProperty("value", "");
    }

    /** Puts in what was written; a number that is not one leaves all as it was. */
    void write(DocTree.Row r, String s) {
        JsonElement v = r.value();
        String dot = s.replace(',', '.');
        if (FormValues.seconds(r)) {
            if (dot.matches("\\d*\\.?\\d+")) tree.set(now(r), String.valueOf(Math.round(Double.parseDouble(dot) * 20)));
        } else if (FormValues.hour(r) && s.matches("\\d{1,2}:\\d{2}")) {
            String[] p = s.split(":");
            double h = Integer.parseInt(p[0]) + Math.min(59, Integer.parseInt(p[1])) / 60.0;
            tree.replace(now(r), new com.google.gson.JsonPrimitive(Math.round(h * 100) / 100.0));
        } else if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) {
            if (dot.matches("-?\\d+(\\.\\d+)?")) tree.replace(now(r), JsonParser.parseString(dot));
        } else if (DocTree.numbers(v)) {
            JsonArray a = new JsonArray();
            for (String p : s.strip().split("[\\s,;]+")) {
                if (!p.matches("-?\\d*\\.?\\d+")) return;
                double d = Double.parseDouble(p);
                if (d == Math.rint(d)) a.add((long) d);
                else a.add(d);
            }
            if (a.size() == v.getAsJsonArray().size()) tree.replace(now(r), a);
        } else {
            tree.set(now(r), s);
        }
    }
}
