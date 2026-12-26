package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.runtime.timeline.Heavens;
import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;

/** Another land in the sky of a scene (D186): which one, how near, and what happens to it. */
final class PlanetCard extends KeyCard {
    PlanetCard(TimelineScreen s) {
        super(s, "planet");
    }

    /** What a land is called: a ready one in plain words, one of the story by its file. */
    static String name(String land) {
        String key = "mce.land." + land;
        return I18n.exists(key) ? I18n.get(key) : SoundPick.words(land.substring(land.indexOf(':') + 1));
    }

    Heavens.Ball ball(String id) {
        var line = s.line();
        return line == null ? null : line.extras().heavens.ball(id, s.time).orElse(null);
    }

    void layout(int left, int top, String id) {
        int track = HeavenKeys.planet(doc(), id);
        Heavens.Ball b = track < 0 ? null : ball(id);
        if (b == null) {
            card.none();
            return;
        }
        JsonObject now = HeavenKeys.now(doc(), track, s.time);
        boolean hidden = now.has("hidden") && now.get("hidden").getAsBoolean();
        card.begin(left, top, t("title"), Icon.PLANET);
        card.keep(null, () -> s.adds.away(id), () -> s.history.remember(s.tree));
        card.tile(Icon.GROW, t("comes"), false, () -> goes(id, "near", Math.min(1, near(b) + 0.35)));
        card.tile(Icon.BREAK, t("breaks"), false, () -> goes(id, "crack", 1));
        card.tile(Icon.EYE, t(hidden ? "show" : "hide"), hidden, () -> {
            s.history.remember(s.tree);
            change(id, k -> {
                if (hidden) k.remove("hidden");
                else k.addProperty("hidden", true);
            });
            s.edited();
        });
        card.choice(t("land"), name(b.land()), () -> land(track));
        Consumer<Consumer<JsonObject>> to = how -> change(id, how);
        // what it is now, also between two keys
        slide(id, "near", near(b), 0, 1, 0.3);
        slide(id, "crack", b.crack(), 0, 1, 0);
        slide(id, "mist", b.mist(), 0, 1, 0.3);
        slide(id, "tone", b.tone(), 0, 1, 0.75);
        card.slider(t("sun"), Card.number(Math.round(b.sun())), b.sun() / 180, p -> to.accept(k -> put(k, "sun", Math.round(p * 36) * 5, 60)));
        double spin = ((b.spin() % 360) + 360) % 360;
        card.slider(t("spin"), Card.number(Math.round(spin)), spin / 360, p -> to.accept(k -> put(k, "spin", Math.round(p * 72) * 5, 0)));
        rest();
    }

    private void slide(String id, String field, double v, double least, double most, double usual) {
        card.slider(t(field), String.valueOf(Math.round(v * 100)), (v - least) / (most - least), p -> change(id, k -> put(k, field, Math.round((least + p * (most - least)) * 100) / 100.0, usual)));
    }

    private static double near(Heavens.Ball b) {
        return Heavens.near(b.gap(), b.size());
    }

    /** The key at the time mark is changed, or the only one there is; between two of them a new one is made. */
    void change(String id, Consumer<JsonObject> how) {
        int track = HeavenKeys.planet(doc(), id);
        JsonObject k = HeavenKeys.meant(doc(), track, s.time);
        if (k == null) k = HeavenKeys.land(doc(), track, s.time, ball(id));
        how.accept(k);
        s.picks.only(k);
        s.picked();
        s.changed();
    }

    void here(String id) {
        s.history.remember(s.tree);
        int track = HeavenKeys.planet(doc(), id);
        JsonObject k = HeavenKeys.now(doc(), track, s.time);
        if (Shots.time(k) != s.time) k = HeavenKeys.land(doc(), track, s.time, ball(id));
        s.picks.only(k);
        s.edited();
    }

    /** From the time mark on something about it changes slowly, up to the next key or the end of the scene. */
    private void goes(String id, String field, double to) {
        int track = HeavenKeys.planet(doc(), id), end = SceneKeys.duration(doc());
        for (var e : SceneKeys.keys(doc(), track)) {
            int t = Shots.time(e.getAsJsonObject());
            if (t > s.time) end = Math.min(end, t);
        }
        if (end - s.time < 10) {
            s.told.say(t("goes.no_time"));
            return;
        }
        Heavens.Ball b = ball(id);
        s.history.remember(s.tree);
        JsonObject from = HeavenKeys.now(doc(), track, s.time);
        if (Shots.time(from) != s.time) from = HeavenKeys.land(doc(), track, s.time, b);
        JsonObject last = HeavenKeys.now(doc(), track, end);
        if (Shots.time(last) != end) last = HeavenKeys.land(doc(), track, end, b);
        last.addProperty(field, to);
        s.picks.only(last);
        s.edited();
        s.seek(end);
        s.told.say(t("goes.told." + field, Card.number(end / 20.0)));
    }

    /** Another land from here to its next change: it is said once for the whole scene. */
    private void land(int track) {
        s.box.open(s.session.known.of("land"), o -> {
            s.history.remember(s.tree);
            JsonObject k = HeavenKeys.now(doc(), track, s.time);
            if (o.value().equals(Heavens.LAND) && k == SceneKeys.key(doc(), track, 0)) k.remove("land");
            else k.addProperty("land", o.value());
            s.edited();
        });
    }
}
