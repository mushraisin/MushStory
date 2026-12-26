package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** A sound of a scene (D186): how loud, how it comes and goes, and shots that change on its beat. */
final class SoundCard extends KeyCard {
    SoundCard(TimelineScreen s) {
        super(s, "sound");
    }

    /** @param key the picked key of a sound, or null */
    void layout(int left, int top, JsonObject key) {
        if (key == null) {
            card.none();
            return;
        }
        SoundWave w = SoundWaves.of(key);
        String id = SceneClip.text(key, "sound");
        card.begin(left, top, Called.brief("sound", id), Icon.SOUND);
        card.keep(s.keys::twice, s.keys::delete, () -> s.history.remember(s.tree));
        card.choice(t("what"), Called.brief("sound", id), () -> s.session.known.sound(s.box, s.session.known.of("sound"), o -> set(key, "sound", o)));
        String kind = key.has("category") ? SceneClip.text(key, "category") : "sfx";
        card.choice(t("category"), EditorText.value("category", kind), () -> s.box.open(
                List.of("music", "ambient", "voice", "sfx").stream().map(c -> new Suggest.Option(c, EditorText.value("category", c))).toList(),
                o -> set(key, "category", o.value())));
        double volume = key.has("volume") ? key.get("volume").getAsDouble() : 1;
        card.slider(t("volume"), String.valueOf(Math.round(volume * 100)), volume / 2, p -> pull(key, "volume", Math.round(p * 40) / 20.0, 1));
        fade(key, "fadeIn");
        fade(key, "fadeOut");
        if (w.bpm() > 0) {
            card.line(t("beat", Math.round(w.bpm())));
            card.button(Icon.MAGNET, t("shots"), () -> shots(key));
        } else if (w == SoundWave.NONE && SoundWaves.of(id) == null) card.line(t("reads"));
        if (key == s.view.loud) card.line(t(SoundLine.levels(key).isEmpty() ? "line" : "line.has"));
        rest();
    }

    private void fade(JsonObject key, String field) {
        int v = SceneKeys.number(key, field);
        card.slider(t(field), Card.number(v / 20.0), Math.sqrt(v / 200.0), p -> pull(key, field, Math.round(p * p * 40) * 5, 0));
    }

    private void pull(JsonObject key, String field, double v, double usual) {
        put(key, field, v, usual);
        s.changed();
    }

    private void set(JsonObject key, String field, String v) {
        s.history.remember(s.tree);
        key.addProperty(field, v);
        s.edited();
    }

    /** Every change of a shot goes to the nearest beat. */
    private void shots(JsonObject key) {
        List<Double> beats = SoundWaves.beats(key);
        int n = Shots.of(doc()).size(), moved = 0;
        if (beats.isEmpty() || n < 2) {
            s.told.say(t("shots.none"));
            return;
        }
        s.history.remember(s.tree);
        for (int i = 1; i < n; i++) {
            List<Shots.Shot> all = Shots.of(doc());
            int was = all.get(i).from(), to = was;
            double least = Double.MAX_VALUE;
            for (double b : beats)
                if (Math.abs(b - was) < least && b > all.get(i - 1).from() + 4) {
                    least = Math.abs(b - was);
                    to = (int) Math.round(b);
                }
            if (to == was || least > 40) continue;
            Shots.border(doc(), all.get(i - 1), all.get(i), to);
            moved++;
        }
        s.edited();
        s.told.say(t("shots.told", moved), I18n.get("mce.editor.cut.told.back"), () -> s.keys.undo(false));
    }
}
