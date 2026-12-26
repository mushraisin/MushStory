package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.SkyLook;
import java.util.function.Consumer;

/** The sky of a scene (D186): ready looks by their colours, and how much there is of what is in it. */
final class SkyCard extends KeyCard {
    SkyCard(TimelineScreen s) {
        super(s, "sky");
    }

    /** @param track the picked track of the sky, or -1 */
    void layout(int left, int top, int track) {
        JsonObject now = track < 0 ? null : HeavenKeys.now(doc(), track, s.time);
        if (now == null) {
            card.none();
            return;
        }
        card.begin(left, top, t("title"), Icon.SKY);
        card.keep(null, s.keys::delete, () -> s.history.remember(s.tree));
        String look = SceneClip.text(now, "look");
        for (SkyLook l : SkyLook.values())
            card.colors(new int[] {l.high, l.middle, l.low, l.glow}, EditorText.value("look", l.id), l.id.equals(look), () -> look(track, l));
        if (look.equals("usual")) {
            rest();
            return;
        }
        Consumer<Consumer<JsonObject>> to = how -> change(track, how);
        slider(now, "clouds", 0.4, 0, 1, 100, to);
        double haze = now.has("haze") ? now.get("haze").getAsDouble() : 2000;
        card.slider(t("haze"), haze >= 1000 ? t("haze.none") : Card.number(Math.round(haze)), Math.log(1000 / Math.min(1000, haze)) / Math.log(1000 / 24.0),
                p -> change(track, k -> put(k, "haze", p < 0.02 ? 2000 : Math.round(1000 * Math.pow(24 / 1000.0, p)), 2000)));
        slider(now, "turn", 0, -180, 180, 0.2, to);
        rest();
    }

    private void look(int track, SkyLook l) {
        s.history.remember(s.tree);
        change(track, k -> {
            k.addProperty("look", l.id);
            for (String own : new String[] {"low", "middle", "high", "glow", "light", "stars"}) k.remove(own);
        });
        s.edited();
        if (SceneKeys.keys(doc(), track).size() > 1) s.told.say(t("look.told", EditorText.value("look", l.id), Card.number(s.time / 20.0)));
    }

    /** The picked key is changed, or the one at the time mark, which is made when there is none. */
    private void change(int track, Consumer<JsonObject> how) {
        JsonObject k = HeavenKeys.meant(doc(), track, s.time);
        if (k == null) k = HeavenKeys.sky(doc(), track, s.time);
        how.accept(k);
        s.picks.only(k);
        s.picked();
        s.changed();
    }

    void here(int track) {
        s.history.remember(s.tree);
        change(track, k -> {});
        s.edited();
    }
}
