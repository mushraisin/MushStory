package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Own;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** A stream: the client carries the player, as it does with all their moving. */
final class CurrentRun extends OwnRun<Own.Current> {
    private List<Vec3> points = List.of();
    private String level = "";

    CurrentRun(Own.Current what) {
        super(what);
    }

    @Override
    protected boolean lifts() {
        return true;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (points.isEmpty()) {
            points = points(p, what.path(), what.anchor());
            level = p.level().dimension().location().toString();
        }
        if (points.size() < 2) return false;
        o.add("points", json(points));
        o.addProperty("level", level);
        return true;
    }
}
