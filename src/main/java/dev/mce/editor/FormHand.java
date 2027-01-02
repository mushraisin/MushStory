package dev.mce.editor;

import dev.mce.client.play.ByHand;
import dev.mce.client.ui.UiField;
import java.util.List;
import java.util.function.Consumer;

/** What a click on a line of a {@link FormView} does: folds it, opens a list for it or a field to write in. */
final class FormHand {
    private final FormView on;

    FormHand(FormView on) {
        this.on = on;
    }

    void act(Form.Line l, double mx, double my) {
        DocTree.Row r = l.row();
        on.box.near(mx, my);
        Consumer<String> then = path -> on.reveal(path, true);
        switch (l.sort()) {
            case HEAD, PIECE, IF -> fold(r);
            case FIELD -> {
                if (Form.flag(l)) on.tree.toggle(r);
                else change(l, mx, my);
            }
            case KIND -> on.edits.kind(on.box, r);
            case SPOT -> {
                if (mx >= on.middle()) on.spots.ask(on.box, r);
                else fold(r);
            }
            case STANDS -> on.spots.stands(on.box);
            case OFFER ->
                on.edits.offer(r, now -> change(new Form.Line(Form.Sort.FIELD, now, l.label(), 0, false), mx, my), then);
            case MORE -> on.edits.more(on.session, on.box, r, r.path().equals(on.root) ? on.only : null, then);
            case ADD -> on.edits.add(on.session, on.box, r, then);
            case NOT, ANY, AND, SWAP -> on.edits.condition(l.sort(), on.session, on.box, r, then);
        }
    }

    void fold(DocTree.Row r) {
        if (!on.tree.collapsed.remove(r.path())) on.tree.collapsed.add(r.path());
    }

    /** Opens a list for what is picked, a field for what is written. */
    void change(Form.Line l, double mx, double my) {
        DocTree.Row r = l.row();
        List<Suggest.Option> all = on.shows.fit(r, on.edits.values(on.session, r));
        boolean window = r.key() != null && ByHand.open(r.key(), a -> on.edits.make(r, a))
                || PickWindow.open(on.tree, r, on.values.typed(r), v -> on.edits.choose(r, v));
        if (window || on.shows.ask(r, all, on.edits, on.session, on.follow)) return;
        on.box.near(mx, my);
        if (Suggest.source(on.tree, r).equals("sound")) {
            on.session.known.sound(on.box, all, id -> on.edits.choose(r, id));
            return;
        }
        if (!all.isEmpty() && !DocTree.numbers(r.value())) {
            on.box.open(EditorText.named(EditorText.field(on.tree, r), all), o -> on.edits.chosen(on.session, r, o, on.follow));
            on.box.free(Suggest.free(on.tree, r));
            if (Suggest.source(on.tree, r).equals("variable")) NewVariable.offer(on.box, on.tree.ns);
            return;
        }
        if (!on.edits.placed(on.session, on.box, r, all, () -> write(l, all))) write(l, all);
    }

    void write(Form.Line l, List<Suggest.Option> all) {
        DocTree.Row r = l.row();
        on.typing = l;
        on.original = on.values.typed(r);
        if (on.original.equals("...")) on.original = ""; // nothing written yet
        int room = on.right - 34 - on.middle();
        if (Form.wordy(l)) {
            WordsBox w = new WordsBox(on.font, 0, 0, room, FormView.ROW).slots(() -> SlotPick.of(on.session.known, on.tree.ns));
            w.setValue(on.original);
            on.field = w;
        } else {
            UiField f = new UiField(on.font, 0, 0, room, 16);
            f.setMaxLength(2000);
            f.setValue(on.original);
            f.moveCursorToEnd(false);
            f.setHighlightPos(0); // typing replaces, arrows keep it
            on.field = f;
        }
        on.field.setFocused(true);
        if (!all.isEmpty()) on.box.open(all); // places under the hand
    }
}
