package dev.mce.runtime.dialogue;

import dev.mce.data.model.Cue;
import dev.mce.data.model.Errand.How;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.Deed;
import dev.mce.runtime.npc.Leaning;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.Reach;
import dev.mce.runtime.story.Inventories;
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
    /** How long an unset place, a way that is closed and somebody who is not there are waited for. */
    private static final int STUCK = 100, CLOSED = 160, NOBODY = 600;
    /** How long a pose with more to do lasts. */
    private static final int SITS = 60;
    /** So far around it the land is kept loaded while it has something to do. */
    private static final double HELD = 30;

    private int sat;

    private static final double NEAR = 2.3, BESIDE = 1.4, REACH = 3.2;

    private final NpcEntity npc;
    private final Acting talk;

    private Cue go;
    private Vec3 goal, way = Vec3.ZERO;
    private int stuck;
    /** Its own time at the last look. */
    private int lived = -1;
    private String with;
    private Deed deed;
    private boolean loose, strides, leans;
    /** What it does ends by itself. */
    private boolean timed;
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
        timed = c.seconds().isPresent();
        Vec3 at = aimed(c) ? talk.place(npc, c) : null;
        How real = Deed.meant(npc.level(), at, c.how());
        if (c.seconds().isEmpty() && !real.lasts()) seconds = real == How.OPEN ? 2.5 : real == How.LOOK ? 3 : 0.3;
        deed = new Deed(npc, at, c.how(), c.item(), c.anim(), null, seconds, c.speed(), talk.where())
                .gives(s -> talk.player().ifPresent(p -> Inventories.hand(p, s)));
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
        leans = timed = false;
        sat = 0;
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

    /** What it was sent for is not done yet; who sits down for good has done it then, and who works is seen working first. */
    boolean busy() {
        if (go != null || !after.isEmpty()) return true;
        if (deed == null) return false;
        return !deed.did() || timed || !deed.how().lasts() || deed.how() == How.WORK && sat <= SITS;
    }

    /** At once at the end of what it was sent for. */
    void hurry() {
        if (deed != null) deed.skip();
        if (goal != null) npc.teleportTo(goal.x, goal.y, goal.z);
    }

    // --- every tick ---

    void tick() {
        // who is sent far away is not forgotten there: the talk waits for them
        if (busy() && npc.tickCount % 10 == 0 && npc.level() instanceof ServerLevel l) Reach.hold(l, npc.position(), 3);
        boolean asleep = npc.isAlive() && npc.tickCount == lived;
        lived = npc.tickCount;
        if (asleep) return; // its land is not awake yet: this is no closed way, and it does not give up
        if (deed != null) {
            boolean was = deed.did(), over = deed.tick();
            if (deed.did() && !was) talk.after(npc, deed);
            if (!deed.arrived() && lost()) {
                NoWay.tell(npc, deed.stand());
                deed.stop();
                over = true;
            }
            // whoever sits down on the way gets up again when there is more of it
            if (!over && !timed && deed.did() && deed.how().lasts() && ++sat > SITS && !after.isEmpty()) {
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

    /** No way leads there. */
    private boolean lost() {
        stuck = closed(deed.stand()) ? stuck + 1 : 0;
        return stuck > CLOSED;
    }

    /** There is no way, and that is not because the land it leads over is still loading. */
    private boolean closed(Vec3 to) {
        if (!npc.motion().blocked()) return false;
        return !(npc.level() instanceof ServerLevel l)
                || Reach.there(l, npc.position()) && (to == null || npc.position().distanceTo(to) > HELD || Reach.there(l, to));
    }

    private void goes() {
        if (goal == null && aimed(go)) {
            // the place is not set yet: wait for it a little, then go on
            npc.getNavigation().stop();
            if (++stuck > STUCK) arrived();
            return;
        }
        LivingEntity to = goal == null ? talk.somebody(whom(go), npc) : null;
        if (goal == null && (to == null || to.level() != npc.level())) {
            // who is not there yet, or is in another world, is waited for rather than taken as reached
            npc.getNavigation().stop();
            if (++stuck > NOBODY) {
                NoWay.tell(npc, null);
                arrived();
            }
            return;
        }
        Vec3 at = goal != null ? goal : to.position();
        double left = npc.position().distanceTo(at);
        if (left < (goal != null ? 0.6 : NEAR)
                || goal != null && left < 1.2 && npc.getNavigation().isDone()) {
            arrived();
            return;
        }
        npc.motion().walkTo(at, go.speed());
        if (!closed(at)) {
            stuck = 0;
        } else if (++stuck > CLOSED) { // it is never put there: it stays as near as it could come, and the author hears of it
            NoWay.tell(npc, at);
            arrived();
        }
    }

    /** A thing is given to the player unless somebody else is named. */
    private static String whom(Cue c) {
        return c.to().orElse(handed(c) ? Cue.PLAYER : "");
    }

    private static boolean handed(Cue c) {
        return c.act() == Cue.Act.GIVE || c.act() == Cue.Act.TAKE;
    }

    /** Too far from each other for a thing to go from hand to hand. */
    boolean apart(Cue c) {
        LivingEntity to = talk.somebody(whom(c), npc);
        return to != null && to.level() == npc.level() && npc.distanceTo(to) > REACH;
    }

    private void arrived() {
        Cue was = go;
        stand();
        npc.setHome(npc.position());
        if (was.act() == Cue.Act.LEAVE) vanish();
        else if (handed(was)) talk.hands(npc, was);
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
        LivingEntity whom = talk.somebody(with, npc);
        if (whom == null || whom.level() != npc.level()) {
            npc.getNavigation().stop();
            return;
        }
        double far = npc.distanceTo(whom);
        Vec3 step = whom instanceof ServerPlayer p ? p.getKnownMovement() : whom.getDeltaMovement();
        boolean walks = step.horizontalDistance() > 0.06;
        if (!walks && far < (npc.getNavigation().isDone() ? 3.2 : 2.2)) {
            npc.getNavigation().stop();
            return;
        }
        // where they walk is judged by some steps, not by one, or the place beside them would jump about
        if (walks) way = way.lerp(new Vec3(step.x, 0, step.z).normalize(), 0.2);
        Vec3 ahead = way.normalize();
        int side = talk.side(npc);
        Vec3 to = walks
                ? whom.position()
                        .add(-ahead.z * side * BESIDE, 0, ahead.x * side * BESIDE)
                        .add(ahead.scale(1.6))
                : whom.position();
        npc.motion().walkTo(to, Mth.clamp(0.55 + far * 0.13, 0.6, 1.7));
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
