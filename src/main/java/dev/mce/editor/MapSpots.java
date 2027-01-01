package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** The places of a map as its document tells them, where they are in the world (D106). */
final class MapSpots {
    private MapSpots() {}

    /** @param index which one it is in the document */
    record Spot(int index, String name, String icon, Vec3 at) {}

    static Optional<AnchorFrame> frame(EditorSession session, String anchor) {
        return session.known.place(anchor, Minecraft.getInstance().level);
    }

    static List<Spot> read(EditorSession session, DocTree tree, String path) {
        List<Spot> out = new ArrayList<>();
        if (Form.row(tree, path).value().getAsJsonObject().get("places") instanceof JsonArray all)
            for (int i = 0; i < all.size(); i++) {
                JsonObject o = all.get(i).getAsJsonObject();
                V3 pos = V3.ZERO;
                if (o.has("pos"))
                    pos = V3.CODEC.parse(JsonOps.INSTANCE, o.get("pos")).getOrThrow();
                Vec3 at;
                if (o.has("anchor")) {
                    var f = frame(session, o.get("anchor").getAsString());
                    if (f.isEmpty()) continue; // not in this world
                    V3 w = f.get().toWorld(pos);
                    at = new Vec3(w.x(), w.y(), w.z());
                } else at = Minecraft.getInstance().player.position().add(pos.x(), pos.y(), pos.z());
                String key = o.has("name") ? o.get("name").getAsString() : "";
                out.add(new Spot(
                        i,
                        tree.text.getOrDefault(key, key),
                        o.has("icon") ? o.get("icon").getAsString() : "",
                        at));
            }
        return out;
    }
}
