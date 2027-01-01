package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** New things on the scale of a scene, each from the plus of its own line (D184), and whole lines that go. */
final class CutAdds {
    private final TimelineScreen s;

    CutAdds(TimelineScreen s) {
        this.s = s;
    }

    private JsonObject doc() {
        return s.tree.doc;
    }

    /** One more of what a line is made of, at the time mark. */
    void plus(CutRows.Row r) {
        if (!r.who().isEmpty()) s.row(r.who());
        switch (r.kind()) {
            case CAMERA -> s.keys.shot(s.time);
            case BODY -> s.told.say(net.minecraft.client.resources.language.I18n.get("mce.editor.cut.told.body"));
            case MOVE, THING -> s.keys.here();
            case ANIM -> anim(r.who());
            case POSE -> s.acts.pose(r.who());
            case WORDS -> words();
            case TEXT -> s.offers.named("screen_text");
            case SOUND -> s.offers.sounds();
            case SKY -> s.picture.sky.here(r.track());
            case PLANET -> s.picture.planet.here(r.who());
            default -> s.offer(r.track(), "tracks[" + r.track() + "].keys");
        }
    }

    /** A line of words, to be typed at once. */
    void words() {
        s.offers.named("subtitle");
    }

    /** A movement picked by its look. */
    void anim(String who) {
        MovesScreen.any(s.session.known, MovesScreen.body(s.tree, who), "", (id, def) -> {
            JsonObject key = new JsonObject(), track = new JsonObject();
            key.addProperty("anim", id);
            JsonArray keys = new JsonArray();
            keys.add(key);
            track.addProperty("type", "anim");
            track.addProperty("target", who);
            track.add("keys", keys);
            s.history.remember(s.tree);
            s.made(SceneOffers.whole(doc(), track, s.time));
        });
    }

    /** Colours of the sky, or another land in it; one of each kind is there at most once under one name. */
    void heaven() {
        List<Suggest.Option> all = new ArrayList<>();
        for (String k : new String[] {"sky", "planet"})
            all.add(new Suggest.Option(k, net.minecraft.client.resources.language.I18n.get("mce.editor.piece." + k)));
        s.box.open(all, o -> {
            if (o.value().equals("planet")) land();
            else if (HeavenKeys.track(doc(), "sky", "") >= 0) s.picture.sky.here(HeavenKeys.track(doc(), "sky", ""));
            else s.offers.named("sky");
        });
    }

    /** One more land, a little aside from the others. */
    private void land() {
        List<String> had = HeavenKeys.planets(doc());
        String id = "planet";
        for (int n = 2; had.contains(id); n++) id = "planet_" + n;
        JsonObject key = new JsonObject(), track = new JsonObject();
        key.addProperty("t", 0);
        if (!had.isEmpty()) key.addProperty("turn", 50 * had.size());
        JsonArray keys = new JsonArray();
        keys.add(key);
        track.addProperty("type", "planet");
        track.addProperty("target", id);
        track.add("keys", keys);
        s.history.remember(s.tree);
        s.made(SceneKeys.add(doc(), -1, track, 0));
        s.told.say(net.minecraft.client.resources.language.I18n.get("mce.editor.cut.planet.told"));
    }

    /** Whether somebody or something of this name is in the scene; nobody always is. */
    boolean there(String who) {
        if (who.isEmpty() || who.equals("player") || HeavenKeys.planet(doc(), who) >= 0) return true;
        for (String list : new String[] {"actors", "props"})
            if (doc().has(list))
                for (var e : doc().getAsJsonArray(list))
                    if (SceneClip.text(e.getAsJsonObject(), "id").equals(who)) return true;
        return false;
    }

    /** The track that says where a character or a thing is, or -1. */
    int track(String who) {
        for (int t = 0; !who.isEmpty() && t < SceneKeys.tracks(doc()).size(); t++) {
            JsonObject track = SceneKeys.track(doc(), t);
            if (track.get("type").getAsString().matches("actor|prop") && SceneClip.target(track).equals(who)) return t;
        }
        return -1;
    }

    /** All keys of a line; of a character with everything they do. */
    List<JsonObject> keys(CutRows.Row r) {
        if (r.kind() != CutRows.Kind.BODY) return r.keys();
        List<JsonObject> out = new ArrayList<>();
        for (int t = 0; t < SceneKeys.tracks(doc()).size(); t++)
            for (var e : SceneKeys.keys(doc(), t))
                if (SceneClip.target(SceneKeys.track(doc(), t)).equals(r.who())
                        || SceneClip.text(e.getAsJsonObject(), "actor").equals(r.who())) out.add(e.getAsJsonObject());
        return out;
    }

    /** Off, but still there; and on again. */
    void mute(CutRows.Row r) {
        s.history.remember(s.tree);
        Set<Integer> tracks = new java.util.TreeSet<>();
        for (CutRows.Item i : r.items()) tracks.add(i.track());
        for (int t = 0; t < SceneKeys.tracks(doc()).size(); t++)
            if (!r.who().isEmpty() && SceneClip.target(SceneKeys.track(doc(), t)).equals(r.who())) tracks.add(t);
        for (int t : tracks) {
            JsonObject track = SceneKeys.track(doc(), t);
            if (r.muted()) track.remove("muted");
            else track.addProperty("muted", true);
        }
        s.edited();
    }

    /** A character or a thing leaves the scene with all they do in it. */
    void away(String who) {
        s.history.remember(s.tree);
        JsonArray tracks = SceneKeys.tracks(doc());
        for (int t = tracks.size() - 1; t >= 0; t--) {
            if (SceneClip.target(SceneKeys.track(doc(), t)).equals(who)) {
                tracks.remove(t);
                continue;
            }
            JsonArray keys = SceneKeys.keys(doc(), t);
            for (int k = keys.size() - 1; k >= 0; k--)
                if (SceneClip.text(keys.get(k).getAsJsonObject(), "actor").equals(who)) keys.remove(k);
            if (keys.isEmpty()) tracks.remove(t);
        }
        for (String list : new String[] {"actors", "props"}) {
            if (!doc().has(list)) continue;
            JsonArray all = doc().getAsJsonArray(list);
            for (int i = all.size() - 1; i >= 0; i--)
                if (SceneClip.text(all.get(i).getAsJsonObject(), "id").equals(who)) all.remove(i);
            if (all.isEmpty()) doc().remove(list);
        }
        s.view.picked = "";
        s.edited();
        s.told.say(
                net.minecraft.client.resources.language.I18n.get("mce.editor.cut.told.away", Script.who(s.tree, who)),
                net.minecraft.client.resources.language.I18n.get("mce.editor.cut.told.back"),
                () -> s.keys.undo(false));
    }

    /** The author comes near to what is picked. */
    void near() {
        String who = s.view.picked;
        Shots.Shot shot = s.shot();
        V3 at = null;
        if (shot != null) {
            ShotKeys.View v = s.eye().film(s.time);
            at = v == null ? null : v.pos();
        } else if (!who.isEmpty()) {
            V3 p = new StepBody(doc()).place(who, s.time);
            at = new V3(p.x(), p.y() + (HereKeys.thing(doc(), track(who)) ? 0 : 1.2), p.z());
        }
        if (at != null) s.eye().to(at);
    }
}
