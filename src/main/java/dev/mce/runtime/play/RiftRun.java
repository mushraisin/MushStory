package dev.mce.runtime.play;

import dev.mce.data.model.Action;
import dev.mce.data.model.Terrain;
import dev.mce.runtime.story.StoryWorld;
import dev.mce.runtime.story.Travel;
import dev.mce.runtime.terrain.Rifts;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Tells the ground to open or to close and waits until it has (D280); the ground itself is in {@link Rifts}. */
final class RiftRun extends OwnRun<Terrain.Rift> {
    private boolean asked;

    RiftRun(Terrain.Rift what) {
        super(what);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        String story = StoryWorld.story(where);
        if (!asked) {
            asked = true;
            if (what.close()) Rifts.close(p.server, story, what.called(), what.seconds());
            else {
                List<Vec3> way = points(p, what.points(), what.anchor());
                if (way.isEmpty()) return false;
                ServerLevel level = Travel.spot(p, what.points().getFirst(), what.anchor()).map(s -> s.level()).orElse(p.serverLevel());
                if (!Rifts.open(level, what, way, where)) return false;
            }
        }
        return Rifts.moves(p.server, story, what.called());
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void load(com.google.gson.JsonObject o) {
        asked = o.has("asked") && o.get("asked").getAsBoolean();
    }

    @Override
    protected void save(com.google.gson.JsonObject o) {
        o.addProperty("asked", asked);
    }
}
