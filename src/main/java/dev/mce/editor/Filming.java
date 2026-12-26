package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** The author flies the camera themselves while the scene plays, and that becomes the shot (D184). */
final class Filming {
    private static final int EVERY = 8, COUNT = 40; // ticks between two points, and before it begins

    private record Seen(int time, ShotKeys.View view) {}

    private final TimelineScreen s;
    private final List<Seen> seen = new ArrayList<>();
    private int number = -1, till, count;
    private boolean free;

    Filming(TimelineScreen s) {
        this.s = s;
    }

    boolean on() {
        return number > 0;
    }

    /** What is written over the picture. */
    String words() {
        return count > 0
                ? I18n.get("mce.editor.cut.film.soon", (count + 19) / 20)
                : I18n.get("mce.editor.cut.film.now", Card.number((till - s.time) / 20.0));
    }

    boolean waits() {
        return count > 0;
    }

    void start(int number) {
        Shots.Shot shot = Shots.of(s.tree.doc).get(number - 1);
        s.told.none();
        free = s.eye().free();
        s.eye().free(false);
        s.seek(shot.from());
        s.eye().free(true); // from where the shot begins
        this.number = number;
        till = shot.till();
        count = COUNT;
        seen.clear();
    }

    /** After the clock of the scene; true while the scene has to stand. */
    void tick() {
        if (!on()) return;
        if (count > 0) {
            if (--count > 0) return;
            seen.add(new Seen(s.time, s.eye().seen()));
            s.togglePlay();
            return;
        }
        boolean over = !s.running || s.time >= till - 1;
        if (over || s.time >= seen.getLast().time + EVERY)
            seen.add(new Seen(Math.clamp(s.time, seen.getLast().time + 1, Math.max(seen.getLast().time + 1, till - 1)), s.eye().seen()));
        if (over) stop();
    }

    void stop() {
        if (!on()) return;
        int n = number;
        number = -1;
        if (s.running) s.togglePlay();
        s.eye().free(free);
        if (seen.size() < 3) return;
        JsonObject doc = s.tree.doc;
        s.history.remember(s.tree);
        Shots.Shot shot = Shots.of(doc).get(n - 1);
        Shots.free(doc, shot, seen.getFirst().view);
        shot.first().addProperty("smooth", true);
        for (Seen x : seen.subList(1, seen.size())) {
            if (x.time <= Shots.time(shot.first())) continue;
            JsonObject k = new JsonObject();
            k.addProperty("t", x.time);
            Shots.place(k, x.view);
            k.addProperty("smooth", true);
            SceneKeys.put(doc, Shots.track(doc), k);
        }
        s.picks.only(Shots.of(doc).get(n - 1).keys());
        s.changed();
        s.seek(shot.from());
        s.told.say(I18n.get("mce.editor.cut.told.filmed"));
    }
}
