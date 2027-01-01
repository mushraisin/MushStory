package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.Hunted;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** The player in a wardrobe, under a bed or in another block, and the breath they hold (D110). */
final class HideRun extends OwnRun<Hunted.Hide> {
    /** The doors stay open for so long when somebody goes in, in ticks. */
    private static final int DOORS = 9;
    /** After the air has run out they breathe loudly for so long and cannot hold it again. */
    private static final int GASP = 45;

    private HidePlace place;
    private Vec3 back;
    private boolean holds;
    private double air = 1;
    private int clock, gasp;

    HideRun(Hunted.Hide what) {
        super(what);
    }

    boolean hidden() {
        return place != null;
    }

    HidePlace place() {
        return place;
    }

    /** Whether somebody right before the place can hear them breathe. */
    boolean breathes() {
        return !holds;
    }

    // --- in and out ---

    boolean enter(ServerPlayer p, BlockPos pos) {
        if (!what.on() || place != null || p.isSpectator() || p.isPassenger() || inTalk(p)) return false;
        Direction to = Direction.fromYRot(p.getYRot() + 180);
        HidePlace h = HidePlace.at(p.level(), pos, what, to);
        if (h == null || taken(p, h)) return false;
        place = h;
        back = p.position();
        clock = 0;
        air = 1;
        holds = false;
        gasp = 0;
        Wardrobe.open(p.level(), h.pos(), true);
        if (h.kind() != HidePlace.Kind.WARDROBE)
            p.level()
                    .playSound(null, h.pos(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.8f, 0.7f);
        put(p, h.body(), h.turn());
        told = null;
        return true;
    }

    private static boolean taken(ServerPlayer p, HidePlace h) {
        for (ServerPlayer other : p.serverLevel().players()) {
            HideRun r = other == p ? null : Hunts.hiding(other.getUUID());
            if (r != null && r.place != null && r.place.pos().equals(h.pos())) return true;
        }
        return false;
    }

    private static void put(ServerPlayer p, Vec3 at, float turn) {
        p.teleportTo(p.serverLevel(), at.x, at.y, at.z, Set.of(), turn, 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
    }

    /** Somebody opens the place and looks at them; for a moment nothing can be done. */
    void found(ServerPlayer p, int by) {
        if (place == null) return;
        found = true;
        holds = false;
        Wardrobe.open(p.level(), place.pos(), true);
        JsonObject o = new JsonObject();
        o.addProperty("found", by);
        send(p, o);
    }

    void leave(ServerPlayer p) {
        if (place == null) return;
        HidePlace h = place;
        place = null;
        found = false;
        p.setInvisible(p.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY));
        Wardrobe.open(p.level(), h.pos(), true);
        Vec3 out =
                p.level().noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(h.before())) ? h.before() : back;
        put(p, out, h.turn());
        clock = -DOORS * 2;
        shut = h.pos();
        told = null;
    }

    private boolean found;
    /** The doors behind somebody who has come out. */
    private BlockPos shut;

    // --- time ---

    @Override
    protected boolean tick(ServerPlayer p) {
        if (returns != null) {
            put(p, returns, p.getYRot());
            returns = null;
        }
        if (place == null) {
            if (shut != null && ++clock >= 0) {
                if (!p.blockPosition().equals(shut)) Wardrobe.open(p.level(), shut, false);
                shut = null;
            }
            return true;
        }
        clock++;
        if (found) return true;
        if (clock == DOORS) Wardrobe.open(p.level(), place.pos(), false);
        if (!place.still(p.level(), what) || p.hurtTime > 0 && clock > DOORS || inTalk(p)) {
            leave(p);
            return true;
        }
        if (p.position().distanceToSqr(place.body()) > 0.05) put(p, place.body(), p.getYRot());
        p.setInvisible(place.kind() != HidePlace.Kind.WARDROBE
                || p.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY));
        if (clock % 10 == 0) forget(p);
        breath(p);
        return true;
    }

    private void breath(ServerPlayer p) {
        if (gasp > 0) gasp--;
        if (!holds) {
            air = Math.min(1, air + 1 / (what.breath() * 12));
            return;
        }
        air -= 1 / (what.breath() * 20 * (1 + GrowRun.more(p, "breath")));
        if (air > 0) return;
        air = 0;
        holds = false;
        gasp = GASP;
        JsonObject o = new JsonObject();
        o.addProperty("gasp", GASP);
        send(p, o);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 1, 0.8f);
        Hunts.noise(p.serverLevel(), p.position(), 7);
    }

    /** Monsters lose whom they cannot see. */
    private static void forget(ServerPlayer p) {
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p))
            m.setTarget(null);
    }

    // --- the client ---

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("inside", place != null);
        JsonArray blocks = new JsonArray();
        what.blocks().forEach(blocks::add);
        o.add("blocks", blocks);
        if (place == null) return true;
        o.addProperty("kind", place.kind().name().toLowerCase(java.util.Locale.ROOT));
        o.add("eye", json(List.of(place.eye())).get(0));
        o.add("block", json(List.of(Vec3.atLowerCornerOf(place.pos()))).get(0));
        o.addProperty("turn", place.turn());
        o.addProperty("air", air);
        return true;
    }

    private static void send(ServerPlayer p, JsonObject o) {
        MceNetwork.send(p, new PlayPayloads.Told("hide", true, o.toString()));
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (place == null || found) return;
        if (o.has("out") && clock > DOORS) leave(p);
        else if (o.has("hold")) holds = o.get("hold").getAsBoolean() && gasp == 0 && air > 0.05;
    }

    @Override
    protected void after(OwnRun<Hunted.Hide> was) {
        HideRun w = (HideRun) was;
        place = w.place;
        back = w.back;
        clock = w.clock;
    }

    @Override
    protected void end(ServerPlayer p) {
        // a new one of the same kind takes the place over
        p.setInvisible(p.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY));
    }

    @Override
    protected void save(JsonObject o) {
        if (place != null) o.add("back", json(List.of(back)).get(0));
    }

    @Override
    protected void load(JsonObject o) {
        if (o.has("back")) returns = vec(o.getAsJsonArray("back"));
    }

    /** Who has left the game in a wardrobe begins before it. */
    private Vec3 returns;
}
