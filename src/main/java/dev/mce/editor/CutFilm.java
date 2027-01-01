package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.data.model.SceneDef;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Takes the small pictures of shots (D184): for a few frames the game shows another moment of the scene, and the author
 * goes on seeing the picture taken last.
 */
final class CutFilm {
    private static final long QUIET = 350; // ms after the last change
    private static final int AFTER = 3; // frames until the game shows the right moment again
    /** What would hide or change what a shot looks like, or belongs to the player. */
    private static final Set<String> OFF =
            Set.of("fade", "filter", "shake", "blur", "control", "look", "jump", "dialogue", "do", "set", "checkpoint");

    private final TimelineScreen s;
    private final ScenePlace place;
    private long changed;
    private int before = 6, after;
    private boolean takes;
    private SceneDef plain;

    CutFilm(TimelineScreen s, ScenePlace place) {
        this.s = s;
        this.place = place;
    }

    void changed() {
        changed = Util.getMillis();
        plain = null;
    }

    /** The game shows another moment now. */
    boolean takes() {
        return takes;
    }

    void stop() {
        takes = false;
        after = 0;
        before = 6;
    }

    /** The scene without words, darkness and choices. */
    private SceneDef plain() {
        if (plain != null) return plain;
        JsonObject d = s.tree.doc.deepCopy();
        JsonArray tracks = SceneKeys.tracks(d);
        for (int t = tracks.size() - 1; t >= 0; t--) {
            if (SceneKeys.track(d, t).get("type").getAsString().matches("subtitle|text|audio")) {
                tracks.remove(t);
                continue;
            }
            JsonArray keys = SceneKeys.keys(d, t);
            for (int k = keys.size() - 1; k >= 0; k--)
                if (OFF.contains(SceneClip.text(keys.get(k).getAsJsonObject(), "action"))) keys.remove(k);
        }
        d.addProperty("letterbox", 0);
        return plain = SceneDef.CODEC.parse(JsonOps.INSTANCE, d).result().orElse(null);
    }

    /** Once in a frame, before the picture of the game is used. */
    void frame() {
        if (before > 0) { // first the author sees the scene
            before--;
            return;
        }
        List<Shots.Shot> shots = s.view.shots;
        boolean quiet = s.rests() && Util.getMillis() - changed > QUIET && plain() != null;
        int time = quiet ? s.view.pictures.wants(shots) : -1;
        if (time >= 0) {
            boolean first = !takes;
            takes = true;
            s.picture.hold(true);
            s.view.pictures.take();
            var mc = Minecraft.getInstance();
            if (first || shown != time)
                NeoForge.EVENT_BUS.post(new ScenePreviewEvent(
                        Optional.of(s.session.known.shot(plain, place.frame(), mc.level, time, false))));
            shown = time;
            return;
        }
        if (takes) {
            s.view.pictures.rest();
            takes = false;
            after = AFTER;
            s.show();
        }
        if (after > 0 && --after == 0) s.picture.hold(false);
    }

    private int shown = -1;
}
