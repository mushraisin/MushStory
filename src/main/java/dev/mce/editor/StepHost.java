package dev.mce.editor;

import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;

/** What the screen of a scene does for the panel of steps (D120). */
record StepHost(TimelineScreen s, EditorSession session, ScenePlace place, SceneOffers offers)
        implements StepPanel.Host {
    @Override
    public void shown() {
        s.changed();
    }

    @Override
    public void added(StepMaker.Made made, boolean words) {
        // with nothing picked the list of what happens is seen, and grows
        if (words) s.select(made.at()[0], made.at()[1]);
        else s.select(TimelineScreen.NONE, TimelineScreen.NONE);
        s.message = I18n.get(words ? "mce.editor.step.write" : "mce.editor.step.added");
    }

    @Override
    public void closed(int time) {
        s.running = false;
        s.setFocused(null);
        s.changed();
        s.seek(time); // after the last step
    }

    @Override
    public void somebody() {
        offers.somebody();
    }

    @Override
    public void thing() {
        s.acts.thing();
    }

    @Override
    public String showPlace(Consumer<PointOut.Mark> then) {
        return place.need(() -> session.point.start(s, false, false, new com.google.gson.JsonArray(), marks -> {
            if (!marks.isEmpty()) then.accept(marks.getLast());
        }));
    }
}
