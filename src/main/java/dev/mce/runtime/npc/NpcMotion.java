package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.V3;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * How an NPC moves: stands and looks at nearby players, walks its patrol, or leads a player
 * along a path (D12). Leading wins over patrol; talking to someone pauses both.
 */
public final class NpcMotion {
    /** Arrival distance (squared) at a path point. */
    private static final double REACHED_SQR = 1.2 * 1.2;
    /** A lead gives up if the follower is gone this long (logout, other dimension). */
    private static final int LOST_TICKS = 20 * 60;

    private static final int STUCK_TICKS = 100;
    /** Navigation is re-issued this often while walking, in case a path failed. */
    private static final int REPATH = 40;

    /** An active lead: walk the points, keep {@code follower} close, call back on arrival. */
    public record Lead(List<Vec3> points, double speed, double maxDistance, UUID follower, Runnable done) {}

    private final NpcEntity npc;
    private int patrolIndex;
    private int patrolDir = 1;
    private int waiting;
    private int repath;
    private Lead lead;
    private int leadIndex;
    private double bestLeft = Double.MAX_VALUE;
    private int stuck;
    private int lost;
    private boolean leadWaiting;

    private final NpcDay day;
    final NpcRound round;
    private final NpcDoors doors;

    NpcMotion(NpcEntity npc) {
        this.npc = npc;
        day = new NpcDay(npc, this);
        round = new NpcRound(npc, this);
        doors = new NpcDoors(npc);
    }

    /** To the place of the hour, without the way. */
    void settle() {
        day.settle();
    }

    /** Sits, lies or works at its place of the hour. */
    boolean rests() {
        return lead == null && (day.rests() || round.rests());
    }

    private void broken() {
        day.broken();
        round.broken();
    }

    public boolean leading() {
        return lead != null;
    }

    /** Leading position for UI and tests: index of the next point, or -1. */
    public int leadIndex() {
        return lead == null ? -1 : leadIndex;
    }

    public boolean waitingForFollower() {
        return lead != null && leadWaiting;
    }

    public void startLead(Lead lead) {
        cancelLead();
        broken();
        this.lead = lead;
        leadIndex = 0;
        resetProgress();
        lost = 0;
        leadWaiting = false;
        repath = 0;
    }

    /** Stops a lead without calling its callback. */
    public void cancelLead() {
        lead = null;
        npc.getNavigation().stop();
    }

    void tick(NpcDef def) { // def may be null
        Directed told = npc.directed;
        if (told != null && !told.tick()) {
            npc.freeBody();
            told = npc.directed = null;
        }
        if (told != null && told.holds() && !leading()) {
            doors.tick();
            broken();
        } else own(def);
        if (told != null) told.look();
    }

    /** Somebody else moves it, but the talk says where it looks. */
    void told() {
        if (npc.directed.tick()) npc.directed.look();
        else npc.directed = null;
    }

    private void own(NpcDef def) {
        if (npc.talkingTo != null && !MceServices.get().dialogues().inDialogue(npc.talkingTo)) npc.talkingTo = null;
        if (npc.talkingTo != null) {
            Player p = npc.level().getPlayerByUUID(npc.talkingTo);
            if (p != null && npc.distanceToSqr(p) < 12 * 12 && !leading()) {
                npc.getNavigation().stop();
                npc.getLookControl().setLookAt(p);
                broken();
                return;
            }
            if (p == null || !leading()) npc.talkingTo = null;
        }
        doors.tick();
        if (lead != null) {
            tickLead();
            return;
        }
        if (def != null && NpcRound.now(npc, def)) {
            day.broken();
            if (!round.tick(def)) lookAround(def);
            return;
        }
        round.broken();
        if (def != null && !def.day().isEmpty()) {
            if (!day.tick(def)) lookAround(def);
        } else if (def != null && def.patrol().isPresent()) {
            tickPatrol(def.patrol().get());
        } else {
            lookAround(def);
            if (def != null && npc.tickCount % 20 == 7) Leaning.usual(npc, def);
        }
    }

    private void tickLead() {
        Player follower = npc.level().getPlayerByUUID(lead.follower());
        if (follower == null || follower.isSpectator()) {
            if (++lost > LOST_TICKS) finishLead();
            npc.getNavigation().stop();
            return;
        }
        lost = 0;
        double dist = Math.sqrt(npc.distanceToSqr(follower));
        // wait for the follower when they fall behind, go on once they are close again
        if (leadWaiting ? dist > lead.maxDistance() * 0.6 : dist > lead.maxDistance()) {
            if (!leadWaiting) npc.getNavigation().stop();
            leadWaiting = true;
            resetProgress();
            npc.getLookControl().setLookAt(follower);
            return;
        }
        leadWaiting = false;
        Vec3 target = npc.flight.over(lead.points().get(leadIndex));
        if (npc.position().distanceToSqr(target) < REACHED_SQR) {
            leadIndex++;
            resetProgress();
            repath = 0;
            if (leadIndex >= lead.points().size()) {
                finishLead();
                npc.getLookControl().setLookAt(follower);
                return;
            }
            target = npc.flight.over(lead.points().get(leadIndex));
        }
        double left = npc.position().distanceTo(target);
        if (left < bestLeft - 0.25) {
            bestLeft = left;
            stuck = 0;
        } else if (++stuck > STUCK_TICKS) {
            // the way is blocked: a story must go on, so step over to the next point
            npc.teleportTo(target.x, target.y, target.z);
            npc.getNavigation().stop();
            resetProgress();
            return;
        }
        walkTo(target, lead.speed());
    }

    private void resetProgress() {
        bestLeft = Double.MAX_VALUE;
        stuck = 0;
    }

    private void finishLead() {
        Lead done = lead;
        lead = null;
        npc.getNavigation().stop();
        // who has a day goes back to it, and its places are counted from where they were put
        if (npc.def().filter(d -> !d.day().isEmpty() || d.routine().isPresent()).isEmpty()) npc.setHome(npc.flight.place());
        patrolIndex = 0;
        done.done().run();
    }

    /** One who keeps watch looks to both sides while standing. */
    private void keepWatch() {
        double a = Math.toRadians(npc.getYRot() + Math.sin(waiting / 12.0) * 70);
        npc.getLookControl()
                .setLookAt(npc.getX() - Math.sin(a) * 4, npc.getEyeY(), npc.getZ() + Math.cos(a) * 4, 8, 30);
    }

    /** Goes on with what it does over and over by one tick; false when there is nothing. */
    public boolean tickRound(NpcDef def) {
        return round.tick(def);
    }

    /** At which step of it they are. */
    public int roundStep() {
        return round.step();
    }

    /** Goes on along a patrol by one tick. */
    public void tickPatrol(NpcDef.Patrol patrol) {
        if (waiting > 0) {
            waiting--;
            if (npc.def().flatMap(NpcDef::senses).isPresent()) keepWatch();
            else lookAround(null);
            return;
        }
        Vec3 home = npc.home();
        V3 p = patrol.points().get(patrolIndex);
        Vec3 target = npc.flight.over(home.add(p.x(), p.y(), p.z()));
        if (npc.position().distanceToSqr(target) < REACHED_SQR) {
            waiting = patrol.waitTicks();
            repath = 0;
            int n = patrol.points().size();
            if (patrol.loop()) {
                patrolIndex = (patrolIndex + 1) % n;
            } else {
                if (patrolIndex + patrolDir >= n || patrolIndex + patrolDir < 0) patrolDir = -patrolDir;
                patrolIndex += patrolDir;
            }
            return;
        }
        walkTo(target, patrol.speed());
    }

    public void walkTo(Vec3 target, double speed) {
        if (npc.getNavigation().isDone() || --repath <= 0) {
            // to the very block: the usual path stops one short, which is not "there" yet
            npc.getNavigation().moveTo(npc.getNavigation().createPath(BlockPos.containing(target), 0), speed);
            repath = REPATH;
        }
    }

    void lookAround(NpcDef def) {
        double range = def != null ? def.lookAt().map(NpcDef.LookAt::range).orElse(0.0) : 6.0;
        if (range <= 0 || !(npc.level() instanceof ServerLevel level)) return;
        ServerPlayer nearest = null;
        double best = range * range;
        for (ServerPlayer p : level.players()) {
            double d = npc.distanceToSqr(p);
            if (d <= best && !p.isSpectator()) {
                best = d;
                nearest = p;
            }
        }
        if (nearest != null) npc.getLookControl().setLookAt(nearest);
    }
}
