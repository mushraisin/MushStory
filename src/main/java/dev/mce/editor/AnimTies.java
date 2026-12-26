package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Binds;
import dev.mce.runtime.anim.Pull;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntSupplier;
import net.minecraft.client.resources.language.I18n;
import org.joml.Vector3f;

/** Ties of an animation document (D47): the field {@code binds}. */
record AnimTies(JsonObject doc, Rig.Host host, IntSupplier time) implements Ties {
    private static final String GROUND = "ground";

    @Override
    public List<To> options(Part end) {
        List<To> out = new ArrayList<>();
        out.add(new To("", I18n.get("mce.editor.tie.free")));
        out.add(new To(GROUND, I18n.get("mce.editor.tie.ground")));
        if (!end.id().endsWith("hand")) return out;
        String side = end.id().startsWith("right") ? "left" : "right";
        for (String to : new String[] {"head", "chest", "body", side + "_forearm", "right_leg", "left_leg"})
            out.add(new To(to, I18n.get("mce.editor.tie." + to)));
        return out;
    }

    private JsonObject find(Part end) {
        if (!doc.has("binds")) return null;
        for (var e : doc.getAsJsonArray("binds")) {
            JsonObject b = e.getAsJsonObject();
            boolean mine = b.get("part").getAsString().equals(end.id());
            if (mine && time.getAsInt() >= SceneKeys.number(b, "from") && time.getAsInt() < until(b)) return b;
        }
        return null;
    }

    private int until(JsonObject b) {
        return b.has("until") ? SceneKeys.number(b, "until") : PoseKeys.length(doc) + 1;
    }

    @Override
    public String now(Part end) {
        JsonObject b = find(end);
        return b == null ? "" : b.get("to").getAsString();
    }

    @Override
    public void tie(Part end, String to) {
        if (to.equals(now(end))) return;
        host.begin();
        Vector3f at = new Pull(host.pose(), end.end(), host.look()).end();
        free(end);
        if (!to.isEmpty()) {
            JsonObject b = new JsonObject();
            b.addProperty("part", end.id());
            b.addProperty("to", to);
            b.add("at", vec(Binds.spot(host.pose(), bone(to), at)));
            if (time.getAsInt() > 0) b.addProperty("from", time.getAsInt());
            // up to the next tie of the same limb, if there is one
            int next = Integer.MAX_VALUE;
            if (!doc.has("binds")) doc.add("binds", new JsonArray());
            for (var e : doc.getAsJsonArray("binds")) {
                JsonObject o = e.getAsJsonObject();
                int from = SceneKeys.number(o, "from");
                if (o.get("part").getAsString().equals(end.id()) && from >= time.getAsInt())
                    next = Math.min(next, from);
            }
            if (next < Integer.MAX_VALUE) b.addProperty("until", next);
            doc.getAsJsonArray("binds").add(b);
        }
        host.undone();
    }

    /** Ends the tie at the time mark; one that starts there goes away. */
    private void free(Part end) {
        JsonObject b = find(end);
        if (b == null) return;
        if (time.getAsInt() > SceneKeys.number(b, "from")) b.addProperty("until", time.getAsInt());
        else doc.getAsJsonArray("binds").remove(b);
        if (doc.getAsJsonArray("binds").isEmpty()) doc.remove("binds");
    }

    @Override
    public boolean pull(Part end, Vector3f to) {
        JsonObject b = find(end);
        if (b == null) return false;
        b.add("at", vec(Binds.spot(host.pose(), bone(b.get("to").getAsString()), to)));
        host.undone();
        return true;
    }

    private static Optional<Bone> bone(String to) {
        for (Bone b : Bone.values()) if (b.id.equals(to)) return Optional.of(b);
        return Optional.empty();
    }

    private static JsonArray vec(V3 v) {
        return SceneKeys.vec(
                Math.round(v.x() * 100) / 100.0, Math.round(v.y() * 100) / 100.0, Math.round(v.z() * 100) / 100.0);
    }
}
