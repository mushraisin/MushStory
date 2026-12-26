package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.function.UnaryOperator;

/** Changes a scene by the steps it was made of (D121): another step in the place of one, one less, all after it anew. */
final class StepEdits {
    private StepEdits() {}

    /** Puts another step in the place of one that is there. */
    static StepMaker.Made change(
            JsonObject scene, int i, Step s, boolean camera, StepShots.Room room, UnaryOperator<String> text) {
        JsonObject note = StepNotes.get(scene, i);
        StepNotes.clear(scene, note);
        StepNotes.forget(scene, i);
        boolean together = StepNotes.is(note, "together");
        int from = StepNotes.from(note), till = StepNotes.till(note);
        return new StepMaker(scene, room, text).put(s, from, till, together, camera, i);
    }

    /** Takes a step out; what comes later comes sooner. */
    static void remove(JsonObject scene, int i) {
        JsonObject note = StepNotes.get(scene, i);
        int from = StepNotes.from(note), till = StepNotes.till(note), length = SceneKeys.duration(scene);
        StepNotes.clear(scene, note);
        StepNotes.forget(scene, i);
        if (StepNotes.is(note, "together")) return;
        StepMaker.shift(scene, till, from - till);
        scene.addProperty("duration", 1);
        SceneKeys.duration(scene, Math.max(StepMaker.TAIL, length - till + from));
    }

    /** Makes the steps from the one at {@code i} on again: people go from where they are now. */
    static void again(JsonObject scene, int i, StepShots.Room room, Map<String, String> texts) {
        for (; i < StepNotes.all(scene).size(); i++) {
            JsonObject note = StepNotes.get(scene, i);
            if (!StepNotes.untouched(scene, note)) continue;
            Step s = StepNotes.step(scene, note, texts);
            String words = StepNotes.text(scene, note);
            if (!new StepBody(scene).knows(s)) continue;
            boolean camera = !note.has("camera") || StepNotes.is(note, "camera");
            change(scene, i, s, camera, room, x -> words);
        }
    }
}
