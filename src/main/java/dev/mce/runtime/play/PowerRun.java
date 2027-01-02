package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Dolls;
import dev.mce.data.model.Effort;
import dev.mce.data.model.Gun;
import dev.mce.data.model.Loose;
import dev.mce.data.model.Power;
import dev.mce.data.model.Shove;
import dev.mce.data.model.Tape;
import dev.mce.data.model.V3;
import dev.mce.runtime.power.Loosen;
import dev.mce.runtime.power.Powers;
import dev.mce.runtime.story.StoryWorld;
import dev.mce.runtime.story.Travel;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Puts something of {@link Powers} into the world, or ends it, and waits until that is done (D282). */
final class PowerRun<P extends Power> extends OwnRun<P> {
    private boolean asked;
    private int id = -1;

    PowerRun(P what) {
        super(what);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        String story = StoryWorld.story(where);
        if (what.off()) {
            if (!asked) Powers.end(p.server, story, what);
            asked = true;
            return Powers.going(p.server, story, what);
        }
        if (!asked) {
            List<Vec3> at = points(p, switch (what) {
                case Power.Ray r -> List.of(r.at(), r.from());
                case Effort e -> e.points();
                case Dolls d -> d.points();
                case Loose l -> l.points();
                case Tape t -> tape(t);
                case Power x -> List.of(x.at());
            }, what.anchor());
            if (at.isEmpty()) return false;
            var spot = Travel.spot(p, what.at(), what.anchor());
            ServerLevel level = spot.map(s -> s.level()).orElse(p.serverLevel());
            if (what instanceof Shove s) {
                Loosen.shove(level, at.getFirst(), s, story);
                return false;
            }
            double turn = what instanceof Gun g ? g.turn() : what instanceof Effort e ? e.turn() : what instanceof Tape t ? t.turn() : what instanceof Dolls d ? d.turn() : 0;
            List<Vec3> two = points(p, List.of(V3.ZERO, new V3(0, 0, 1)), what.anchor()); // how the place is turned
            Vec3 d = two.get(1).subtract(two.get(0));
            float way = (float) (turn + Math.toDegrees(Math.atan2(-d.x, d.z)));
            id = Powers.begin(p, level, what, at, way, where);
            asked = true;
        }
        if (id < 0) id = Powers.find(p.server, story, what); // the game has begun anew meanwhile
        return Powers.waits(p.server, id);
    }

    /** The screen, the camera, what it looks at, and where somebody is seen. */
    private static List<V3> tape(Tape t) {
        List<V3> all = new java.util.ArrayList<>(List.of(t.at(), t.eye(), t.aim()));
        all.addAll(t.way());
        return all;
    }

    @Override
    protected List<Action> over() {
        return what.own() ? List.of() : what.then();
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("asked", asked);
    }

    @Override
    protected void load(JsonObject o) {
        asked = o.has("asked") && o.get("asked").getAsBoolean();
    }
}
