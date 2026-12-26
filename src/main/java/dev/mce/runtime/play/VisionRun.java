package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.Sleuth;
import dev.mce.runtime.story.Actions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Traces only the player sees; coming to the end of one tells the story what they have learned. */
final class VisionRun extends OwnRun<Sleuth.Vision> {
    private static final double NEAR = 4;

    private final Set<Integer> seen = new TreeSet<>();
    private List<List<Vec3>> ways;
    private String level;

    VisionRun(Sleuth.Vision what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (ways == null) {
            List<List<Vec3>> all = new ArrayList<>();
            for (var t : what.traces()) {
                List<Vec3> way = points(p, t.path(), t.anchor());
                if (way.isEmpty()) return false;
                all.add(way);
            }
            ways = all;
            level = p.level().dimension().location().toString();
        }
        JsonArray w = new JsonArray();
        ways.forEach(x -> w.add(json(x)));
        o.add("ways", w);
        o.addProperty("level", level);
        JsonArray s = new JsonArray();
        seen.forEach(s::add);
        o.add("seen", s);
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        int i = o.get("at").getAsInt();
        if (ways == null || seen.contains(i)) return;
        List<Vec3> way = ways.get(i);
        if (way.get(way.size() - 1).distanceTo(p.position()) > NEAR) return;
        seen.add(i);
        told = null;
        Actions.run(p, what.traces().get(i).actions(), where);
    }

    @Override
    protected void save(JsonObject o) {
        if (ways != null) {
            JsonArray w = new JsonArray();
            ways.forEach(x -> w.add(json(x)));
            o.add("ways", w);
            o.addProperty("level", level);
        }
        JsonArray s = new JsonArray();
        seen.forEach(s::add);
        o.add("seen", s);
    }

    @Override
    protected void load(JsonObject o) {
        if (o.has("ways")) {
            ways = new ArrayList<>();
            for (var w : o.getAsJsonArray("ways")) {
                List<Vec3> way = new ArrayList<>();
                w.getAsJsonArray().forEach(v -> way.add(vec(v.getAsJsonArray())));
                ways.add(way);
            }
            level = o.get("level").getAsString();
        }
        o.getAsJsonArray("seen").forEach(x -> seen.add(x.getAsInt()));
    }
}
