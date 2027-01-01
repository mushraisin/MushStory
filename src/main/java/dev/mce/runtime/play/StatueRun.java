package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Unwatched;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;

/** A character that moves only while nobody looks (D112). */
final class StatueRun extends BodyRun<Unwatched.Statue> {
    private static final double GOT = 1.35, NEAR = 3.2, FAR = 16;
    private static final int AGAIN = 40, PEACE = 100;
    /** The lids are shut in these ticks after a blink has begun. */
    private static final int SHUT = 3, OPENS = 9;

    private int age, away, peace, pose, blink = 20;
    private double moved, step;

    /** The player has seen it: before that it would not be fair to come. In the end it comes anyway. */
    private int waits = 400;

    StatueRun(Unwatched.Statue what) {
        super(what);
    }

    private boolean find(ServerPlayer p) {
        return find(p, what.npc(), () -> {
            boolean placed = what.pos().isPresent() || what.anchor().isPresent();
            List<Vec3> spot = placed ? points(p, List.of(what.pos().orElse(V3.ZERO)), what.anchor()) : List.of();
            return spot.isEmpty() ? HuntWays.unseen(p) : spot.get(0);
        });
    }

    @Override
    protected void came(ServerPlayer p) {
        faces(p);
        say(p, true);
    }

    @Override
    protected double claim(ServerPlayer p) {
        return super.claim(p) * (peace > 0 || Hunts.hidden(p.getUUID()) ? 4 : 1);
    }

    private void release(ServerPlayer p) {
        if (p != null && npc != null && alone) say(p, false);
        release();
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (what.seconds() > 0 && !dev.mce.runtime.story.StoryPause.away(p) && ++age > what.seconds() * 20) return false;
        if (!find(p)) return true;
        if (lead != null) {
            if (peace > 0) peace--;
            pose = ((StatueRun) lead).pose;
            waits = ((StatueRun) lead).waits;
            return true;
        }
        if (npc.tickCount % AGAIN == 0) say(p, true);
        if (peace > 0) peace--;
        if (p.level() != npc.level() || busy(p) || npc.talkingTo != null) {
            npc.getNavigation().stop();
            return true;
        }
        blinks(p);
        var box = npc.getBoundingBox();
        boolean shut = blink >= SHUT && blink < OPENS;
        boolean seen =
                Gaze.on(p.serverLevel(), box, x -> x != p || !shut) && (!what.dark() || Gaze.lit(p.serverLevel(), box));
        if (seen && away > 0) faces(p);
        if (seen) waits = 0;
        else if (waits > 0) waits--;
        away = seen ? 0 : away + 1;
        if (seen || waits > 0 || peace > 0 || away < (shut ? 1 : 3)) {
            stands();
            return true;
        }
        comes(p, shut);
        return true;
    }

    /** Only who looks at it blinks: it would be of no use otherwise. */
    private void blinks(ServerPlayer p) {
        if (what.blinks() <= 0) return;
        if (blink < 20) {
            blink++;
            return;
        }
        if (npc.distanceTo(p) > 24 || !Gaze.sees(p, npc.getBoundingBox())) return;
        step++;
        if (step < what.blinks() * 20) return;
        step = 0;
        blink = 0;
        JsonObject o = new JsonObject();
        o.addProperty("name", what.name());
        o.addProperty("blink", true);
        MceNetwork.send(p, new PlayPayloads.Told("statue", true, o.toString()));
    }

    private void stands() {
        npc.getNavigation().stop();
        npc.setDeltaMovement(0, Math.min(0, npc.getDeltaMovement().y), 0);
        npc.setSpeed(0);
    }

    private void comes(ServerPlayer p, boolean quick) {
        Vec3 was = npc.position();
        double far = npc.distanceTo(p);
        faces(p);
        if (far < GOT) {
            if (quick || p.isSpectator() || Hunts.hidden(p.getUUID())) return;
            stands();
            peace = PEACE;
            npc.level().playSound(null, npc, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1, 0.5f);
            Actions.run(p, what.caught(), where);
            return;
        }
        if (Hunts.hidden(p.getUUID()) && far < NEAR) {
            stands();
            return;
        }
        if (away % 5 == 0 || npc.getNavigation().isDone())
            npc.getNavigation().moveTo(p.getX(), p.getY(), p.getZ(), what.speed() * (quick ? 3.4 : 1.7));
        moved += was.subtract(npc.xo, npc.yo, npc.zo).horizontalDistance();
        if (moved > 1) {
            moved = 0;
            var s = sound();
            npc.level()
                    .playSound(
                            null,
                            npc,
                            s.getStepSound(),
                            SoundSource.HOSTILE,
                            s.getVolume() * 0.9f,
                            s.getPitch() * 0.5f);
        }
        List<ResourceLocation> all = what.held();
        int now = far < NEAR ? all.size() - 1 : (int) Math.round((all.size() - 2) * (1 - Math.min(1, far / FAR)));
        now = Math.clamp(now, 0, all.size() - 1);
        if (now == pose) return;
        pose = now;
        say(p, true);
    }

    private void faces(ServerPlayer p) {
        Vec3 way = p.position().subtract(npc.position());
        float turn = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        npc.setYRot(turn);
        npc.setYBodyRot(turn);
        npc.setYHeadRot(turn);
        npc.setXRot((float) -Math.toDegrees(Math.atan2(p.getEyeY() - npc.getEyeY(), way.horizontalDistance())));
    }

    private SoundType sound() {
        return what.material()
                .map(m -> BuiltInRegistries.BLOCK.get(m).defaultBlockState())
                .orElse(Blocks.STONE.defaultBlockState())
                .getSoundType();
    }

    private void say(ServerPlayer p, boolean on) {
        JsonObject o = new JsonObject();
        o.addProperty("name", what.name());
        o.addProperty("body", npc.getId());
        o.addProperty(
                "pose", what.held().get(Math.min(pose, what.held().size() - 1)).toString());
        o.addProperty(
                "material", what.material().map(ResourceLocation::toString).orElse(""));
        show(p, "statue", on, o);
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void end(ServerPlayer p) {
        release(p);
    }

    @Override
    protected void after(OwnRun<Unwatched.Statue> was) {
        begins = ((StatueRun) was).begins;
    }

    @Override
    protected void gone() {
        release(null);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("age", age);
        Vec3 at = npc != null ? npc.position() : begins;
        if (at != null) o.add("at", json(List.of(at)).get(0));
    }

    @Override
    protected void load(JsonObject o) {
        age = o.has("age") ? o.get("age").getAsInt() : 0;
        begins = o.has("at") ? vec(o.getAsJsonArray("at")) : null;
    }
}
