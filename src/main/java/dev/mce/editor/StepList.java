package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.editor.Step.Need;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.language.I18n;

/** The steps a scene was made of (D121), and the one that is being changed in {@link StepPanel}. */
final class StepList {
    private final StepPanel p;
    private final DocTree tree;
    /** Which one is changed, or -1: a new one is made. */
    private int now = -1;

    StepList(StepPanel p, DocTree tree) {
        this.p = p;
        this.tree = tree;
    }

    boolean on() {
        return p.on();
    }

    boolean picked() {
        return now >= 0;
    }

    int now() {
        return now;
    }

    /** One line for every step, and one to go on with a new one. */
    List<Script.Line> lines() {
        List<Script.Line> out = new ArrayList<>();
        for (int i = 0; i < StepNotes.all(tree.doc).size(); i++) {
            JsonObject n = StepNotes.get(tree.doc, i);
            if (!StepNotes.lives(tree.doc, n)) continue;
            Step s = StepNotes.step(tree.doc, n, tree.text);
            String type = switch (s.does()) {
                case SAY -> "subtitle";
                case PAUSE, FADE -> "camera";
                case TAKE, PUT, GIVE -> "prop";
                default -> "actor";
            };
            String words = s.does().needs(Need.WORDS) && !s.words().isEmpty()
                    ? p.name(s.who()) + ": \"" + s.words() + "\""
                    : sentence(p, s);
            out.add(new Script.Line(StepNotes.from(n), i, 0, type, words));
        }
        return out;
    }

    /** The step as it is read: who - what - to whom. */
    static String sentence(StepPanel p, Step s) {
        List<String> out = new ArrayList<>();
        Step.Does does = s.does();
        if (does.needs(Need.WHO)) out.add(p.name(s.who()));
        out.add(I18n.get("mce.editor.step." + does.id()));
        if (does.needs(Need.GESTURE)) out.add(Called.brief("animation", Step.Gesture.of(s.with()).anim()));
        else if (s.at() != null) out.add(I18n.get("mce.editor.step.there"));
        else if (!s.to().isEmpty()) out.add(p.name(s.to()));
        else if (!s.ready()) out.add("?");
        if (does.needs(Need.ITEM)) out.add(item(s.with()));
        return String.join(" - ", out);
    }

    static String item(String id) {
        return id.isEmpty() ? I18n.get("mce.editor.step.held") : Called.brief("item", id);
    }

    /** Takes a step into the panel to change it; the same one again lets it go. */
    void pick(int i) {
        if (i == now) {
            fresh(StepMaker.lastKey(tree.doc));
            return;
        }
        JsonObject n = StepNotes.get(tree.doc, i);
        now = i;
        Step s = StepNotes.step(tree.doc, n, tree.text);
        boolean camera = !n.has("camera") || StepNotes.is(n, "camera");
        p.load(s, StepNotes.from(n), camera, StepNotes.is(n, "together"));
    }

    /** A new step at a moment. */
    void fresh(int time) {
        now = -1;
        p.fresh(time);
    }

    /** The next new step goes right after the one that is changed. */
    void next() {
        fresh(StepNotes.till(StepNotes.get(tree.doc, now)));
    }

    /** The list may be another one after undo. */
    void check() {
        now = -1;
    }

    /** Puts the changed step into a scene in the place of the old one. */
    StepMaker.Made change(JsonObject scene, Map<String, String> texts, java.util.function.UnaryOperator<String> made) {
        String key = StepNotes.text(scene, StepNotes.get(scene, now));
        boolean[] used = {key == null};
        return StepEdits.change(scene, now, p.step(), p.camera, p::free, words -> {
            if (used[0]) return made.apply(words); // a talk in the place of a line has more of them
            used[0] = true;
            texts.put(key, words);
            tree.changedText.add(key);
            return key;
        });
    }

    /** All after a step are made anew: who goes somewhere goes from where they are now. */
    void after(int i, Map<String, String> texts) {
        StepEdits.again(tree.doc, i, p::free, new HashMap<>(texts));
        tree.dirty = true;
    }

    /** Takes the picked step out of the scene. */
    void remove() {
        tree.history.remember(tree);
        int i = now;
        StepEdits.remove(tree.doc, i);
        after(i, tree.text);
        fresh(StepMaker.lastKey(tree.doc));
        p.told = I18n.get("mce.editor.step.removed");
    }
}
