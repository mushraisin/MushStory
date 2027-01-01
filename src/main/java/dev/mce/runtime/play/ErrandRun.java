package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Errand;
import dev.mce.data.model.Errand.How;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.Deed;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import java.util.List;
import dev.mce.runtime.story.Inventories;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A character does one thing after another in the world (D118). */
final class ErrandRun extends BodyRun<Errand> {
    /** The words are over the head so long, and heard so far. */
    private static final int SAYS = 80, HEARD = 16;
    /** So near the player has to be for the character to be looked for. */
    private static final double NEAR = 48;
    /** A thing is handed over from so near. */
    private static final double REACH = 3.2;

    private int step;
    /** How many steps have been done in all, so that others who play see each one once. */
    private int count, seen;

    private boolean then;
    /** What this player was too far away to hear; it is said when they come. */
    private String owed;

    private Deed deed;
    private Vec3 last;
    private ItemStack before = ItemStack.EMPTY;

    ErrandRun(Errand what) {
        super(what);
    }

    @Override
    protected boolean again(Errand now) {
        return now.equals(what) && !then;
    }

    private Errand.Step step() {
        return what.steps().get(step);
    }

    private Vec3 place(ServerPlayer p, V3 pos) {
        List<Vec3> at = points(p, List.of(pos), what.anchor());
        return at.isEmpty() ? null : at.get(0);
    }

    @Override
    protected void came(ServerPlayer p) {
        before = npc.getMainHandItem().copy();
    }

    /** The one who began it goes on with it; whoever is far away does not. */
    @Override
    protected double claim(ServerPlayer p) {
        return npc != null && p.level() == npc.level() ? 1 : 1e6;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (what.steps().isEmpty()) return false;
        if (npc == null || npc.isRemoved()) {
            deed = null;
            Vec3 at = last != null ? last : step().pos().map(v -> place(p, v)).orElse(null);
            if (at != null && at.distanceTo(p.position()) > NEAR) return true;
        }
        if (!find(p, what.npc(), () -> Guests.place(p, 3))) return true;
        last = npc.position();
        npc.errand(step + 1, what.steps().size());
        if (owed != null && hears(p)) says(p, owed);
        if (lead instanceof ErrandRun l) return follows(p, l);
        boolean held = npc.talkingTo != null
                || npc.directed != null && npc.directed.holds()
                || npc.pair().isPresent() || npc.sceneActor();
        if (held && (deed == null || !deed.arrived() || !deed.rests())) return true;
        if (deed == null) deed = begin(p);
        if (deed == null) return true; // its place is not there
        if (misses(p)) {
            deed.stop();
            deed = null;
            return true;
        }
        boolean was = deed.did(), over = deed.tick();
        if (deed.did() && !was) {
            count++;
            before = deed.holds(before);
            did(p, step);
        }
        boolean end = step == what.steps().size() - 1 && !what.again();
        if (end && deed.did() && !over && lasts() && !then) {
            then = true; // they stay there, the story goes on
            Actions.run(p, what.then(), where);
        }
        if (!over) return true;
        deed = null;
        if (end) return false;
        step = (step + 1) % what.steps().size();
        return true;
    }

    /** The player has walked away before the thing was in their hands: after them. */
    private boolean misses(ServerPlayer p) {
        return deed.how() == How.GIVE && deed.arrived() && !deed.did() && npc.distanceTo(p) > REACH;
    }

    /** What the other one's run does is seen here too; each player's story hears of it once. */
    private boolean follows(ServerPlayer p, ErrandRun l) {
        int n = what.steps().size();
        if (!l.what.equals(what)) return true;
        deed = l.deed; // goes on with it when the other one leaves
        before = l.before;
        while (seen < l.count) did(p, seen % n);
        step = l.step;
        count = l.count;
        if (l.then && !then) {
            then = true;
            Actions.run(p, what.then(), where);
        }
        return true;
    }

    private boolean lasts() {
        return step().seconds().isEmpty() && deed.how().lasts();
    }

    private Deed begin(ServerPlayer p) {
        Errand.Step s = step();
        boolean up = s.how() == How.PLAYER || s.how() == How.GIVE;
        Vec3 at = up
                ? p.position()
                        .add(npc.position().subtract(p.position()).normalize().scale(1.7))
                : s.pos().map(v -> place(p, v)).orElse(null);
        if (at == null && s.pos().isPresent()) return null;
        float zero = what.anchor()
                .flatMap(AnchorStore.get(p.server)::find)
                .map(a -> a.yaw())
                .orElse(0f);
        How how = s.how() == How.PLAYER ? How.GO : s.how();
        Float turn = up
                ? Float.valueOf((float) Math.toDegrees(Math.atan2(at.x - p.getX(), p.getZ() - at.z)))
                : s.turn().map(t -> zero + t.floatValue()).orElse(null);
        boolean end = step == what.steps().size() - 1 && !what.again();
        How real = Deed.meant(npc.level(), at, how);
        double seconds = s.seconds()
                .orElse(end && real.lasts() ? -1.0 : real.usual(s.anim().isPresent()));
        return new Deed(npc, at, how, s.item(), s.anim(), turn, seconds, what.speed(), where)
                .gives(x -> Inventories.hand(p, x));
    }

    private void did(ServerPlayer p, int which) {
        seen++;
        Errand.Step s = what.steps().get(which);
        s.say().ifPresent(t -> {
            if (hears(p)) says(p, t);
            else if (!what.again()) owed = t; // what is done over and over is only heard by who is there
        });
        Actions.run(p, s.does(), where);
    }

    private boolean hears(ServerPlayer p) {
        return p.level() == npc.level()
                && npc.distanceTo(p) < HEARD
                && !p.isDeadOrDying()
                && !MceServices.get().npcs().busy(p.getUUID());
    }

    private void says(ServerPlayer p, String text) {
        owed = null;
        MceNetwork.send(p, new NpcPayloads.Bark(npc.getId(), text, SAYS));
    }

    @Override
    protected List<dev.mce.data.model.Action> over() {
        return then ? List.of() : what.then();
    }

    private void lets() {
        if (npc == null || !alone) return;
        if (deed != null) deed.stop();
        npc.setItemSlot(EquipmentSlot.MAINHAND, before.copy());
    }

    @Override
    protected void end(ServerPlayer p) {
        lets();
        deed = null;
        release();
    }

    @Override
    protected void gone() {
        end(null);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("step", step);
        o.addProperty("then", then);
    }

    @Override
    protected void load(JsonObject o) {
        step = Math.min(o.get("step").getAsInt(), Math.max(0, what.steps().size() - 1));
        then = o.get("then").getAsBoolean();
    }
}
