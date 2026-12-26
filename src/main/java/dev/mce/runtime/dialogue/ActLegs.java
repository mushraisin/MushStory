package dev.mce.runtime.dialogue;

import dev.mce.data.model.Cue;
import dev.mce.data.model.Errand.How;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.Deed;
import dev.mce.runtime.npc.Leaning;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Where a character of a talk goes and what it does there (D147). */
final class ActLegs {
    /** One who cannot come there steps over: a story goes on. */
    private static final int STUCK = 100, SITS = 60;
    private int sat;

    private static final double NEAR = 2.3, BESIDE = 1.4, LOST = 24;

    private final NpcEntity npc;
    private final Acting talk;

    private Cue go;
    private Vec3 goal, way = Vec3.ZERO, beside;
    private double best;
    private int stuck, repath;
    private String with;
    private Deed deed;
    private boolean loose, strides, leans;
    /** The other parts of its way. */
    private final Deque<Cue> after = new ArrayDeque<>();

    ActLegs(NpcEntity npc, Acting talk) {
        this.npc = npc;
        this.talk = talk;
    }

    /** The same legs in another talk. */
    ActLegs of(Acting other) {
        ActLegs l = new ActLegs(npc, other);
        l.deed = deed;
        deed = null;
        return l;
    }

    // --- remarks ---

    void begin(Cue c) {
        switch (c.act()) {
            case USE -> use(c);
            case FOLLOW -> follow(c);
            case LEAVE -> {
                if (aimed(c)) go(c);
                else vanish();
            }
            default -> go(c);
        }
    }

    /** Where it goes after that. */
    void then(Cue c) {
        after.add(c);
    }

    /** It is told something else: the rest of its way is no more. */
    void forget() {
        after.clear();
    }

    /** The next part of its way. */
    private void next() {
        if (!after.isEmpty() && !npc.isRemoved()) begin(after.poll());
    }

    void go(Cue c) {
        stand();
        go = c;
        best = Double.MAX_VALUE;
        stuck = 0;
        goal = aimed(c) ? talk.place(npc, c) : null;
        gait(c.anim());
    }

    void follow(Cue c) {
        follow(c.to().orElse(Cue.PLAYER));
        gait(c.anim());
    }

    void follow(String whom) {
        stand();
        with = whom;
    }

    void use(Cue c) {
        stand();
        double seconds = c.seconds().orElse(-1.0);
        Vec3 at = aimed(c) ? talk.place(npc, c) : null;
        How real = Deed.meant(npc.level(), at, c.how());
        if (c.seconds().isEmpty() && !real.lasts()) seconds = real == How.OPEN ? 2.5 : real == How.LOOK ? 3 : 0.3;
        deed = new Deed(npc, at, c.how(), c.item(), c.anim(), null, seconds, c.speed(), talk.where());
    }

    /** Goes to the wall or the table a pose leans on; false when there is none. */
    boolean lean(ResourceLocation anim) {
        Deed d = Leaning.deed(npc, anim);
        if (d == null) return false;
        stand();
        deed = d;
        leans = true;
        return true;
    }

    /** What it did before the talk goes on. */
    void takes(Deed d) {
        deed = d;
    }

    /** It leans on something because a remark says so. */
    boolean leans() {
        return leans && deed != null;
    }

    void free() {
        stand();
        loose = true;
    }

    private static boolean aimed(Cue c) {
        return c.pos().isPresent() || c.anchor().isPresent();
    }

    /** Leaves off with whatever it was at. */
    void stand() {
        if (deed != null) deed.stop();
        deed = null;
        leans = false;
        go = null;
        goal = null;
        with = null;
        loose = false;
        gait(Optional.empty());
        npc.getNavigation().stop();
    }

    /** How they go, as long as it is not as usual. */
    private void gait(Optional<ResourceLocation> how) {
        if (how.isEmpty() && !strides) return;
        strides = how.isPresent();
        MceNetwork.near(
                npc,
                new KitPayloads.Move(
                        npc.getId(),
                        strides,
                        how.map(ResourceLocation::toString),
                        Optional.empty(),
                        false,
                        6,
                        true,
                        true,
                        Optional.empty(),
                        Optional.empty()));
    }

    // --- what is asked about it ---

    /** It moves as the talk says and not by itself. */
    boolean told() {
        return go != null || with != null || deed != null || !after.isEmpty();
    }

    boolean loose() {
        return loose;
    }

    /** Sits, lies or works: its body does not turn. */
    boolean fixed() {
        return deed != null && deed.arrived();
    }

    /** What it was sent for is not done yet. */
    boolean busy() {
        return go != null || deed != null && !deed.did() || !after.isEmpty();
    }

    /** At once at the end of what it was sent for. */
    void hurry() {
        if (deed != null) deed.skip();
        if (goal != null) npc.teleportTo(goal.x, goal.y, goal.z);
    }

    // --- every tick ---

    void tick() {
        if (deed != null) {
            boolean over = deed.tick();
            // whoever sits down on the way gets up again when there is more of it
            if (!over && deed.did() && deed.how().lasts() && !after.isEmpty() && ++sat > SITS) {
                deed.stop();
                over = true;
            }
            if (over) {
                sat = 0;
                deed = null;
                npc.setHome(npc.position());
                next();
            }
        } else if (go != null) goes();
        else if (with != null) follows();
    }

    private void goes() {
        LivingEntity to = goal == null ? talk.somebody(go.to().orElse("")) : null;
        Vec3 at = goal != null ? goal : to == null ? null : to.position();
        double left = at == null ? 0 : npc.position().distanceTo(at);
        if (left < (goal != null ? 0.6 : NEAR) || goal != null && left < 1.2 && npc.getNavigation().isDone()) {
            arrived();
            return;
        }
        if (left < best - 0.25) {
            best = left;
            stuck = 0;
        } else if (++stuck > STUCK) {
            if (goal != null) npc.teleportTo(at.x, at.y, at.z);
            arrived();
            return;
        }
        npc.motion().walkTo(at, go.speed());
    }

    private void arrived() {
        Cue was = go;
        stand();
        npc.setHome(npc.position());
        if (was.act() == Cue.Act.LEAVE) vanish();
        else next();
    }

    /** Not to be seen any more; without a puff when nobody looks. */
    void vanish() {
        if (npc.level() instanceof ServerLevel level && level.getNearestPlayer(npc, 20) != null)
            level.sendParticles(ParticleTypes.POOF, npc.getX(), npc.getY() + 0.9, npc.getZ(), 14, 0.3, 0.5, 0.3, 0.02);
        npc.discard();
    }

    /** At the side of who walks, a little ahead, so that they see each other. */
    private void follows() {
        LivingEntity whom = talk.somebody(with);
        if (whom == null) return;
        double far = npc.distanceTo(whom);
        if (far > LOST && whom.onGround()) {
            Vec3 at = whom.position()
                    .subtract(Vec3.directionFromRotation(0, whom.getYRot()).scale(1.5));
            if (npc.level().noCollision(npc.getType().getSpawnAABB(at.x, at.y, at.z)))
                npc.teleportTo(at.x, at.y, at.z);
            return;
        }
        Vec3 step = whom instanceof ServerPlayer p ? p.getKnownMovement() : whom.getDeltaMovement();
        boolean walks = step.horizontalDistance() > 0.06, idle = npc.getNavigation().isDone();
        // where they walk is judged by some steps, not by one, or the place beside them would jump about
        if (walks) way = way.lerp(new Vec3(step.x, 0, step.z).normalize(), 0.2);
        if (!walks && far < (idle ? 3.2 : 2.2)) {
            npc.getNavigation().stop();
            beside = null;
            return;
        }
        if (--repath > 0) return;
        repath = 6;
        Vec3 ahead = way.normalize();
        int side = talk.side(npc);
        Vec3 to = walks
                ? whom.position()
                        .add(-ahead.z * side * BESIDE, 0, ahead.x * side * BESIDE)
                        .add(ahead.scale(1.6))
                : whom.position();
        if (!idle && beside != null && beside.distanceTo(to) < 0.9) return;
        beside = to;
        npc.getNavigation().moveTo(to.x, to.y, to.z, Mth.clamp(0.55 + far * 0.13, 0.6, 1.7));
    }

    /** The talk is over. One who sits, lies or works there stays so until something else is wanted of it. */
    boolean stays() {
        return deed != null && deed.did() && deed.how().lasts() && !npc.isRemoved();
    }

    void leave() {
        forget();
        boolean moved = told();
        stand();
        if (moved && !npc.isRemoved()) npc.setHome(npc.position());
    }
}
