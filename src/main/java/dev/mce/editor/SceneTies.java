package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.Contact;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Pull;
import dev.mce.runtime.anim.Reach;
import dev.mce.runtime.anim.Touches;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.resources.language.I18n;
import org.joml.Vector3f;

/** Ties of a body in a scene (D47): a hand is held by a {@code touch} key, on somebody, a thing or a place. */
record SceneTies(
        DocTree tree,
        RigBoard.Host host,
        java.util.function.IntSupplier time,
        Supplier<String> who,
        Supplier<Map<String, Touches.Body>> bodies)
        implements Ties {
    private static final String HERE = "@here";

    private static boolean hand(Part end) {
        return end.id().endsWith("hand");
    }

    @Override
    public List<To> options(Part end) {
        if (!hand(end)) return List.of();
        List<To> out = new ArrayList<>();
        out.add(new To("", I18n.get("mce.editor.tie.free")));
        out.add(new To(HERE, I18n.get("mce.editor.tie.here")));
        for (Suggest.Option o : Suggest.bodies(tree))
            if (!o.value().equals(who.get())) out.add(new To(o.value(), I18n.get("mce.editor.tie.who", o.value())));
        if (tree.doc.has("props"))
            for (var p : tree.doc.getAsJsonArray("props")) {
                String id = p.getAsJsonObject().get("id").getAsString();
                out.add(new To(id, I18n.get("mce.editor.tie.who", id)));
            }
        return out;
    }

    /** The touch that holds this hand now, with the keys it is in. */
    private record Held(JsonArray keys, JsonObject key) {}

    private Held find(Part end) {
        if (!hand(end)) return null;
        String side = end.id().startsWith("right") ? "right" : "left";
        Held out = null;
        for (int t = 0; t < SceneKeys.tracks(tree.doc).size(); t++) {
            for (var e : SceneKeys.keys(tree.doc, t)) {
                JsonObject k = e.getAsJsonObject();
                if (!k.has("action") || !k.get("action").getAsString().equals("touch")) continue;
                String hand = k.has("hand") ? k.get("hand").getAsString() : "right";
                int from = SceneKeys.number(k, "t"), now = time.getAsInt();
                boolean mine =
                        k.get("actor").getAsString().equals(who.get()) && (hand.equals(side) || hand.equals("both"));
                if (mine && now >= from && now < from + Math.max(1, SceneKeys.number(k, "ticks")))
                    out = new Held(SceneKeys.keys(tree.doc, t), k);
            }
        }
        return out;
    }

    @Override
    public String now(Part end) {
        Held h = find(end);
        return h == null
                ? ""
                : h.key.has("pos") ? HERE : h.key.has("to") ? h.key.get("to").getAsString() : "";
    }

    @Override
    public void tie(Part end, String to) {
        if (to.equals(now(end))) return;
        host.begin();
        Touches.Body me = bodies.get().get(who.get());
        Vector3f palm = new Pull(host.pose(), end.end(), host.look()).end();
        Held h = find(end);
        if (h != null) {
            int gone = time.getAsInt() - SceneKeys.number(h.key, "t");
            if (gone > 0) h.key.addProperty("ticks", gone);
            else h.keys.remove(h.key);
        }
        if (!to.isEmpty() && me != null) {
            JsonObject k = new JsonObject();
            k.addProperty("t", time.getAsInt());
            k.addProperty("action", "touch");
            k.addProperty("actor", who.get());
            k.addProperty("hand", end.id().startsWith("right") ? "right" : "left");
            V3 at = me.toScene(palm);
            if (to.equals(HERE)) k.add("pos", vec(at));
            else k.addProperty("to", to);
            Touches.Body other = bodies.get().get(to);
            if (other != null) k.addProperty("at", nearest(other, at).id);
            k.addProperty("ticks", Math.max(1, host.length() - time.getAsInt()));
            put(k);
        }
        host.undone();
    }

    /** Into the first event track, or a new one. */
    private void put(JsonObject key) {
        JsonArray tracks = SceneKeys.tracks(tree.doc);
        int track = -1;
        for (int t = 0; t < tracks.size() && track < 0; t++)
            if (SceneKeys.track(tree.doc, t).get("type").getAsString().equals("event")) track = t;
        if (track < 0) {
            JsonObject made = new JsonObject();
            made.addProperty("type", "event");
            made.add("keys", new JsonArray());
            tracks.add(made);
            track = tracks.size() - 1;
        }
        SceneKeys.put(tree.doc, track, key);
    }

    /** The part of the other body the hand is closest to. */
    private static Contact nearest(Touches.Body other, V3 hand) {
        Contact best = Contact.RIGHT_SHOULDER;
        double near = Double.MAX_VALUE;
        for (Contact c : Contact.values()) {
            V3 p = other.toScene(Reach.point(other.pose(), c, false, other.lookPitch(), other.lookYaw()));
            double far = Math.pow(p.x() - hand.x(), 2) + Math.pow(p.y() - hand.y(), 2) + Math.pow(p.z() - hand.z(), 2);
            if (far >= near) continue;
            near = far;
            best = c;
        }
        return best;
    }

    /** Only a place can be pulled; a hand on somebody stays on them. */
    @Override
    public boolean pull(Part end, Vector3f to) {
        Held h = find(end);
        Touches.Body me = bodies.get().get(who.get());
        if (h == null || me == null) return false;
        if (h.key.has("pos")) h.key.add("pos", vec(me.toScene(to)));
        host.undone();
        return true;
    }

    private static JsonArray vec(V3 v) {
        return SceneKeys.vec(
                Math.round(v.x() * 100) / 100.0, Math.round(v.y() * 100) / 100.0, Math.round(v.z() * 100) / 100.0);
    }
}
