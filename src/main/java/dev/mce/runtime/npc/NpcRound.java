package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.Errand;
import dev.mce.data.model.Errand.How;
import dev.mce.data.model.Hour;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.Routine;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * What a character does over and over (D221). Where nobody is, the land is not loaded and nobody walks there: when it
 * is loaded again, the character is at the step it would have come to by then. A step in land that is not loaded is
 * not done, it only takes its time.
 */
final class NpcRound {
    private static final double SEEN = 40, HEARD = 16, NEAR = 48;
    private static final int GAP = 40, SAYS = 80;
    /** Blocks in a tick at a speed of 1. */
    private static final double PACE = 0.16;

    private final NpcEntity npc;
    private final NpcMotion motion;
    private int step;
    /** When this step began, and when it was last worked on. */
    private long since, last;
    /** Whether it has ever begun. */
    private boolean begun;

    private int lastAge;
    private Deed deed;
    private boolean did;
    /** What is in the hand between the steps. */
    private ItemStack carries;

    NpcRound(NpcEntity npc, NpcMotion motion) {
        this.npc = npc;
        this.motion = motion;
    }

    static boolean now(NpcEntity npc, NpcDef def) {
        return def.routine()
                .filter(r -> r.at(Hour.of(npc.level().getDayTime())))
                .isPresent();
    }

    int step() {
        return step;
    }

    /** Something else moved the character: the step begins anew after it. */
    void broken() {
        if (deed == null) return;
        deed.stop();
        deed = null;
        hand(carries);
    }

    boolean rests() {
        return deed != null && deed.arrived();
    }

    /** @return false when there is nothing to do: they stand and look around */
    boolean tick(NpcDef def) {
        if (!(npc.level() instanceof ServerLevel level)) return false;
        Routine r = def.routine().orElseThrow();
        if (step >= r.steps().size()) step = 0;
        long now = level.getGameTime();
        // the ticks it was not there for; what it did instead of this does not count
        long gone = !begun ? 0 : now - last - Math.max(0, npc.tickCount - lastAge);
        if (!begun) since = now;
        begun = true;
        last = now;
        lastAge = npc.tickCount;
        if (gone > GAP) later(level, r, now);
        if (deed == null && !begin(level, r, now)) return true;
        if (deed == null) return false;
        boolean over = deed.tick();
        if (deed.did() && !did) {
            did = true;
            done(level, r.steps().get(step));
        }
        if (!over) return true;
        switch (deed.how()) {
            case PUT -> carries = own(def);
            case WORK, LIGHT, LIE -> {} // a tool is put away
            default -> carries = npc.getMainHandItem().copy();
        }
        deed = null;
        hand(carries);
        next(r, now);
        return true;
    }

    private void next(Routine r, long now) {
        step = (step + 1) % r.steps().size();
        since = now;
    }

    private static ItemStack own(NpcDef def) {
        return def.held().hand().map(NpcRound::stack).orElse(ItemStack.EMPTY);
    }

    private static ItemStack stack(ResourceLocation item) {
        return new ItemStack(BuiltInRegistries.ITEM.get(item));
    }

    private void hand(ItemStack s) {
        if (s != null) npc.setItemSlot(EquipmentSlot.MAINHAND, s.copy());
    }

    // --- a step ---

    /** @return true when there is a deed, or no place for one; false while time goes by */
    private boolean begin(ServerLevel level, Routine r, long now) {
        Errand.Step s = r.steps().get(step);
        did = false;
        if (s.how() == How.PLAYER) {
            ServerPlayer p = near(level, NEAR);
            if (p == null) {
                next(r, now);
                return false;
            }
            Vec3 way = npc.position().subtract(p.position());
            Vec3 at = p.position().add(way.normalize().scale(1.7));
            float yaw = (float) Math.toDegrees(Math.atan2(at.x - p.getX(), p.getZ() - at.z));
            start(r, s, at, How.GO, yaw);
            return true;
        }
        Vec3 at = place(level, r, s);
        if (at == null && s.pos().isPresent()) return true;
        if (at != null) {
            boolean there = level.isPositionEntityTicking(BlockPos.containing(at));
            if (!there || npc.position().distanceTo(at) > SEEN / 2 && unseen(level, at)) {
                if (now - since < took(level, r, s, npc.position())) {
                    if (there || unseen(level, npc.position()))
                        npc.getNavigation().stop();
                    else towards(level, at, r.speed());
                    return false;
                }
                if (!there) { // they have been there and are on their way back
                    if (s.how() == How.TAKE)
                        carries = s.item().map(NpcRound::stack).orElse(carries);
                    if (s.how() == How.PUT)
                        carries = npc.def().map(NpcRound::own).orElse(ItemStack.EMPTY);
                    hand(carries);
                    next(r, now);
                    return false;
                }
            }
        }
        Float turn = s.turn().map(t -> yaw(level, r) + t.floatValue()).orElse(null);
        start(r, s, at, s.how(), turn);
        if (at != null && npc.position().distanceTo(at) > SEEN / 2 && unseen(level, at)) deed.skip();
        return true;
    }

    private void start(Routine r, Errand.Step s, Vec3 at, How how, Float turn) {
        How real = Deed.meant(npc.level(), at, how);
        carries = npc.getMainHandItem().copy();
        deed = new Deed(
                npc,
                at,
                how,
                s.item(),
                s.anim(),
                turn,
                seconds(s, real),
                r.speed(),
                npc.npcId().map(Object::toString).orElse(""));
        deed.tidy();
    }

    private static double seconds(Errand.Step s, How how) {
        return s.seconds().orElse(how.usual(s.anim().isPresent()));
    }

    /** Some steps to a place that is too far away to be loaded, as long as somebody looks. */
    private void towards(ServerLevel level, Vec3 at, double speed) {
        Vec3 way = at.subtract(npc.position()).multiply(1, 0, 1);
        Vec3 to = npc.position().add(way.normalize().scale(Math.min(12, way.length())));
        if (!level.isPositionEntityTicking(BlockPos.containing(to)))
            npc.getNavigation().stop();
        else motion.walkTo(Stands.floor(level, to), speed);
    }

    private Vec3 place(ServerLevel level, Routine r, Errand.Step s) {
        return s.pos().map(v -> place(level, r, v, npc.home())).orElse(null);
    }

    /** Null when the place it is counted from is not in this dimension. */
    static Vec3 place(ServerLevel level, Routine r, V3 pos, Vec3 home) {
        if (r.anchor().isEmpty()) return home.add(pos.x(), pos.y(), pos.z());
        return AnchorStore.get(level.getServer())
                .find(r.anchor().get())
                .filter(a -> a.dimension().equals(level.dimension()))
                .map(a -> a.frame().toWorld(pos))
                .map(w -> new Vec3(w.x(), w.y(), w.z()))
                .orElse(null);
    }

    private static float yaw(ServerLevel level, Routine r) {
        return r.anchor()
                .flatMap(AnchorStore.get(level.getServer())::find)
                .map(AnchorStore.Anchor::yaw)
                .orElse(0f);
    }

    // --- where nobody is ---

    /** How many ticks a step takes with the way there. */
    private int took(ServerLevel level, Routine r, Errand.Step s, Vec3 from) {
        Vec3 at = place(level, r, s);
        double far = at == null ? 0 : from.distanceTo(at);
        double pace = PACE * r.speed() * npc.def().map(NpcDef::speed).orElse(NpcDef.USUAL_SPEED);
        return (int) Math.min(72000, far / pace + 22 + seconds(s, s.how()) * 20);
    }

    /** It was not there for a while: now it is where it would have come to. */
    private void later(ServerLevel level, Routine r, long now) {
        if (deed != null) deed.stop();
        deed = null;
        List<Errand.Step> all = r.steps();
        int[] took = new int[all.size()];
        Vec3 from = npc.position();
        for (int k = 0; k < took.length; k++) { // the way to the first one is as long as from the last
            int i = (step + k) % took.length;
            took[i] = took(level, r, all.get(i), from);
            Vec3 at = place(level, r, all.get(i));
            if (at != null) from = at;
        }
        int then = Routine.after(took, step, now - since);
        for (int i = step; i != then; i = (i + 1) % took.length) {
            Errand.Step s = all.get(i);
            if (s.how() == How.TAKE) carries = s.item().map(NpcRound::stack).orElse(carries);
            if (s.how() == How.PUT) carries = npc.def().map(NpcRound::own).orElse(ItemStack.EMPTY);
            Vec3 at = place(level, r, s);
            if (at == null || !level.isPositionEntityTicking(BlockPos.containing(at))) continue;
            Vec3 was = npc.position(), to = npc.flight.over(Uses.before(level, Uses.block(level, at), How.LOOK, was));
            npc.teleportTo(to.x, to.y, to.z);
            Reach.moved(npc, was);
        }
        npc.setNoGravity(npc.def().flatMap(NpcDef::flies).isPresent()); // it may have been sitting
        npc.stopAnimation();
        hand(carries);
        step = then;
        since = now;
    }

    private static boolean unseen(ServerLevel level, Vec3 a) {
        return level.players().stream().noneMatch(p -> p.distanceToSqr(a) < SEEN * SEEN);
    }

    // --- who is near ---

    private ServerPlayer near(ServerLevel level, double far) {
        return level.players().stream()
                .filter(p -> !p.isSpectator() && !p.isDeadOrDying() && p.distanceTo(npc) < far && npc.seenBy(p))
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(npc)))
                .orElse(null);
    }

    /** All who are near hear it; what the story does then, it does for the nearest one. */
    private void done(ServerLevel level, Errand.Step s) {
        s.say()
                .ifPresent(text -> level.players().stream()
                        .filter(p -> p.distanceTo(npc) < HEARD
                                && npc.seenBy(p)
                                && !MceServices.get().npcs().busy(p.getUUID()))
                        .forEach(p -> MceNetwork.send(p, new NpcPayloads.Bark(npc.getId(), text, SAYS))));
        if (s.does().isEmpty()) return;
        ServerPlayer p = near(level, NEAR);
        if (p != null)
            Actions.run(p, s.does(), "npc " + npc.npcId().map(Object::toString).orElse(""));
    }

    // --- the file ---

    void save(CompoundTag tag) {
        if (!begun) return;
        tag.putInt("mce_step", step);
        tag.putLong("mce_step_since", since);
        tag.putLong("mce_step_last", last);
        if (carries != null && !carries.isEmpty())
            tag.putString(
                    "mce_carries",
                    BuiltInRegistries.ITEM.getKey(carries.getItem()).toString());
    }

    void load(CompoundTag tag) {
        if (!tag.contains("mce_step")) return;
        begun = true;
        step = tag.getInt("mce_step");
        since = tag.getLong("mce_step_since");
        last = tag.getLong("mce_step_last");
        lastAge = npc.tickCount;
        carries = Optional.ofNullable(ResourceLocation.tryParse(tag.getString("mce_carries")))
                .filter(i -> tag.contains("mce_carries"))
                .map(NpcRound::stack)
                .orElse(ItemStack.EMPTY);
    }
}
