package dev.mce.runtime.npc;

import dev.mce.data.model.Errand.How;
import dev.mce.data.model.Hour;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Keeps the hours of a character (D88): walks to the place of the hour and does there what is written. */
final class NpcDay {
    private static final double NEAR = 0.9, SEEN = 40;
    /** The clock was turned rather than went on. */
    private static final long JUMP = 1500;

    private static final int STUCK = 100;

    private final NpcEntity npc;
    private final NpcMotion motion;
    private int keeps = -1;
    private boolean there, shows;
    private long lastTick, lastTime;
    private double best;
    private Deed deed;
    private int stuck;

    NpcDay(NpcEntity npc, NpcMotion motion) {
        this.npc = npc;
        this.motion = motion;
    }

    /** The line of the day that holds now. */
    static Optional<Hour> now(NpcEntity npc, NpcDef def) {
        List<Hour> day = def.day();
        return day.isEmpty()
                ? Optional.empty()
                : Optional.of(day.get(Hour.now(day, Hour.of(npc.level().getDayTime()))));
    }

    /** Something else moved the character: the hour begins anew after it. */
    void broken() {
        if (deed != null) deed.stop();
        deed = null;
        if (shows) npc.stopAnimation();
        shows = there = false;
        best = Double.MAX_VALUE;
        stuck = 0;
    }

    boolean rests() {
        return deed != null ? deed.arrived() : there && shows;
    }

    void settle() {
        lastTick = 0;
    }

    /** @return true while the character is on the way; false when they stand where they belong */
    boolean tick(NpcDef def) {
        if (!(npc.level() instanceof ServerLevel level)) return false;
        int i = Hour.now(def.day(), Hour.of(level.getDayTime()));
        Hour h = def.day().get(i);
        long tick = level.getGameTime(), time = level.getDayTime();
        // nobody was here to see the way, or the clock was turned
        boolean skip = tick - lastTick > 40 || Math.abs(time - lastTime) > JUMP;
        lastTick = tick;
        lastTime = time;
        if (i != keeps) {
            broken();
            keeps = i;
        }
        AnchorStore.Anchor a =
                h.anchor().flatMap(AnchorStore.get(level.getServer())::find).orElse(null);
        if (h.anchor().isPresent() && (a == null || !a.dimension().equals(level.dimension()))) return false;
        V3 w = a == null ? null : a.frame().toWorld(h.pos());
        Vec3 to = npc.flight.over(
                w == null ? npc.home().add(h.pos().x(), h.pos().y(), h.pos().z()) : new Vec3(w.x(), w.y(), w.z()));
        if (h.how().isPresent() || h.anim().flatMap(Leaning::rest).isPresent())
            return uses(level, h, a == null ? 0 : a.yaw(), to, skip);
        double left = npc.position().distanceTo(to);
        if (left > (there ? NEAR + 0.6 : NEAR)) {
            if (there) broken();
            if (skip || left > SEEN / 2 && unseen(level, to)) {
                npc.teleportTo(to.x, to.y, to.z);
                npc.getNavigation().stop();
                return true;
            }
            if (left < best - 0.25) {
                best = left;
                stuck = 0;
            } else if (++stuck > STUCK && unseen(level, to)) { // nobody sees it put there
                npc.teleportTo(to.x, to.y, to.z);
                broken();
                return true;
            }
            motion.walkTo(to, h.speed());
            return true;
        }
        if (!there) {
            there = true;
            npc.getNavigation().stop();
            h.anim().ifPresent(x -> {
                npc.playAnimation(x, true, 1);
                shows = true;
            });
        }
        float zero = a == null ? 0 : a.yaw();
        h.turn().ifPresent(t -> {
            float yaw = zero + t.floatValue();
            npc.setYRot(yaw);
            npc.setYBodyRot(yaw);
            if (h.anim().isPresent()) npc.setYHeadRot(yaw);
        });
        // a talk may have shown gestures of its own in between
        if (shows && npc.tickCount % 20 == 0 && npc.storyAnim() == null)
            npc.playAnimation(h.anim().get(), true, 1);
        return h.anim().isPresent();
    }

    /** They sit, lie or work there all the hour (D118). */
    private boolean uses(ServerLevel level, Hour h, float zero, Vec3 to, boolean skip) {
        if (deed == null)
            deed = new Deed(
                    npc,
                    to,
                    h.how().orElse(How.GO),
                    Optional.empty(),
                    h.anim(),
                    h.turn().map(t -> zero + t.floatValue()).orElse(null),
                    -1,
                    h.speed(),
                    npc.npcId().map(Object::toString).orElse(""));
        if (skip || !deed.arrived() && npc.position().distanceTo(to) > SEEN / 2 && unseen(level, to)) deed.skip();
        deed.tick();
        return true;
    }

    private boolean unseen(ServerLevel level, Vec3 to) {
        return level.players().stream()
                .noneMatch(p -> p.distanceToSqr(npc) < SEEN * SEEN || p.distanceToSqr(to) < SEEN * SEEN);
    }
}
