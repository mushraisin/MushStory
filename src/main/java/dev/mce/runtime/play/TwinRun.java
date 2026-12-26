package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Realm;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import java.util.Optional;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The player goes over between two places built alike (D90). */
final class TwinRun extends OwnRun<Realm.Twin> {
    private static final int PAUSE = 16;
    /** The picture closes before the player is moved. */
    private static final int CLOSE = 7;

    private int pause, going = -1;
    private boolean other;

    TwinRun(Realm.Twin what) {
        super(what);
        if (what.swap()) going = CLOSE;
    }

    @Override
    protected boolean again(Realm.Twin now) {
        if (now.swap()) begin();
        return now.swap();
    }

    private void begin() {
        going = CLOSE;
        told = null;
    }

    private record Side(ServerLevel level, AnchorStore.Anchor at) {}

    private Side side(ServerPlayer p, Optional<String> name) {
        return name.flatMap(AnchorStore.get(p.server)::find)
                .map(a -> new Side(p.server.getLevel(a.dimension()), a))
                .orElse(null);
    }

    private boolean near(ServerPlayer p, Side s) {
        return s != null
                && s.level == p.level()
                && p.position().distanceToSqr(s.at.x(), s.at.y(), s.at.z()) < what.radius() * what.radius();
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        other = near(p, side(p, what.other()));
        o.addProperty("there", other);
        o.addProperty("going", going >= 0);
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (!what.key() || pause > 0 || going >= 0 || busy(p)) return;
        if (to(p) == null) {
            JsonObject no = new JsonObject();
            no.addProperty("no", true);
            dev.mce.runtime.net.MceNetwork.send(
                    p, new dev.mce.runtime.net.PlayPayloads.Told("twin", true, no.toString()));
            pause = PAUSE;
            return;
        }
        begin();
    }

    private record Way(ServerLevel level, Vec3 at, float turn) {}

    /** The same spot of the other place, or null when there is no room. */
    private Way to(ServerPlayer p) {
        Side a = side(p, what.anchor()), b = side(p, what.other());
        if (a == null || b == null) return null;
        Side from = near(p, a) ? a : near(p, b) ? b : null;
        if (from == null) return null;
        Side to = from == a ? b : a;
        V3 w = to.at.frame().toWorld(from.at.frame().toLocal(new V3(p.getX(), p.getY(), p.getZ())));
        for (double up : new double[] {0, 0.5, 1, 2, -1}) {
            Vec3 at = new Vec3(w.x(), w.y() + up, w.z());
            if (to.level.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(at)))
                return new Way(to.level, at, to.at.yaw() - from.at.yaw());
        }
        return null;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (pause > 0) pause--;
        if (going < 0 || --going >= 0) return true;
        Way w = to(p);
        pause = PAUSE;
        if (w != null) p.teleportTo(w.level, w.at.x, w.at.y, w.at.z, Set.of(), p.getYRot() + w.turn, p.getXRot());
        told = null;
        return true;
    }
}
