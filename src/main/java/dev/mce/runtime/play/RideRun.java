package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.Way;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Carries a player along a way (D84); they look round and may steer a little. */
final class RideRun extends OwnRun<Own.Ride> {
    private Way way;
    private Carrier carrier;
    private NpcEntity npc;
    private double along, aside;
    private boolean arrived;

    RideRun(Own.Ride what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (way == null) {
            List<Vec3> points = points(p, what.path(), what.anchor());
            if (points.size() < 2) return false;
            way = Way.of(Way.smooth(points));
        }
        o.add("points", json(way.points()));
        return true;
    }

    @Override
    protected boolean lifts() {
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (way == null || p.isDeadOrDying()) return true;
        if (carrier == null || carrier.isRemoved()) {
            if (what.npc().isPresent() && !Guests.may(p)) return true;
            board(p);
        }
        if (p.getVehicle() != carrier && !p.startRiding(carrier, true)) return true;
        double left = way.length() - along;
        if (!busy(p) || along > 0)
            along += what.speed() / 20 * Math.min(1, Math.min(along / 5 + 0.15, left / 5 + 0.12));
        if (what.width() > 0) {
            double to = Mth.clamp(aside - Math.signum(p.xxa) * 0.28, -what.width(), what.width());
            aside = Mth.lerp(0.8, aside, to);
        }
        put();
        arrived = along >= way.length() - 0.05;
        return !arrived;
    }

    private void board(ServerPlayer p) {
        carrier = new Carrier(MceServices.get().npcs().types().carrier(), p.level());
        carrier.shows(what.carrier());
        put();
        carrier.yRotO = carrier.getYRot();
        p.stopRiding();
        p.teleportTo(p.serverLevel(), carrier.getX(), carrier.getY(), carrier.getZ(), carrier.getYRot(), 5);
        p.serverLevel().addFreshEntity(carrier);
        p.startRiding(carrier, true);
        if (what.carrier().equals(Own.Ride.ROPE)) play(p, "hang", true, 1);
        what.npc().ifPresent(id -> {
            npc = MceServices.get()
                    .npcs()
                    .find(p, id, 48)
                    .orElseGet(() -> Guests.at(p.serverLevel(), id, carrier.position(), carrier.getYRot()));
            MceServices.get().progress().world().leaves(npc);
            npc.motion().cancelLead();
            npc.startRiding(carrier, true);
        });
    }

    private void put() {
        Vec3 at = way.point(along), ahead = way.point(Math.min(way.length(), along + 0.8));
        Vec3 behind = way.point(Math.max(0, along - 0.8)), to = ahead.subtract(behind);
        float yaw =
                to.horizontalDistanceSqr() < 1e-6 ? carrier.getYRot() : (float) Math.toDegrees(Mth.atan2(-to.x, to.z));
        float pitch = (float) -Math.toDegrees(Mth.atan2(to.y, to.horizontalDistance()));
        Vec3 side = Vec3.directionFromRotation(0, yaw + 90);
        at = at.add(side.scale(aside)).add(0, carrier.hang(), 0);
        carrier.setPos(at);
        carrier.setYRot(yaw);
        carrier.setXRot(pitch);
    }

    @Override
    protected void end(ServerPlayer p) {
        if (carrier == null) return;
        boolean here = p.getVehicle() == carrier;
        Vec3 at = carrier.position();
        carrier.free();
        if (npc != null) {
            npc.stopRiding();
            Vec3 aside =
                    at.add(Vec3.directionFromRotation(0, carrier.getYRot() + 90).scale(1.1));
            npc.teleportTo(aside.x, aside.y, aside.z);
            npc.setHome(aside);
            Guests.leave(npc);
        }
        if (here) p.stopRiding();
        carrier.discard();
        if (what.carrier().equals(Own.Ride.ROPE)) still(p);
        if (here) p.teleportTo(at.x, at.y + (arrived ? 0.1 : 0), at.z);
        p.resetFallDistance();
        carrier = null;
    }

    @Override
    protected void gone() {
        if (carrier == null) return;
        carrier.free();
        if (npc != null) npc.stopRiding();
        carrier.discard();
        carrier = null;
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("along", along);
    }

    @Override
    protected void load(JsonObject o) {
        if (o.has("along")) along = o.get("along").getAsDouble();
    }
}
