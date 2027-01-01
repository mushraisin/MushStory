package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Realm;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Bad weather of the story: the client shows it, here is what it does to the body. */
final class DisasterRun extends OwnRun<Realm.Disaster> {
    private static final int FALL = 40;

    private int age, next = 30, hits = -1;
    private Vec3 spot;

    DisasterRun(Realm.Disaster what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("age", age);
        return true;
    }

    @Override
    protected boolean waits() {
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        age++;
        cover(p);
        if (what.kind() == Realm.Kind.METEORS) meteors(p);
        else if (what.harm() && age % 20 == 0) harm(p);
        return what.seconds() == 0 || age < what.seconds() * 20;
    }

    /** What falls stays on the ground, for everybody in the world. */
    private void cover(ServerPlayer p) {
        Drifts.Of of = switch (what.kind()) {
            case BLIZZARD -> Drifts.Of.SNOW;
            case SAND -> Drifts.Of.SAND;
            case ASH -> Drifts.Of.ASH;
            default -> null;
        };
        if (of == null || what.covers() == 0) return;
        Drifts.of(p.serverLevel())
                .fall(p.serverLevel(), p.blockPosition(), of, what.covers(), what.power(), what.stays());
    }

    private void meteors(ServerPlayer p) {
        if (hits == age) {
            if (what.covers() > 0)
                Drifts.of(p.serverLevel())
                        .burn(p.serverLevel(), BlockPos.containing(spot), 1 + (what.covers() + 1) / 2, what.stays());
            for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(spot, spot).inflate(4)))
                if (what.harm() && e.position().distanceTo(spot) < 4) {
                    e.hurt(p.damageSources().inFire(), (float) (3 + 5 * what.power()));
                    e.igniteForSeconds(2);
                    Vec3 away = e.position().subtract(spot).normalize().scale(0.8);
                    e.push(away.x, 0.45, away.z);
                    e.hurtMarked = true;
                }
        }
        if (--next > 0 || hits > age) return;
        var r = p.getRandom();
        next = (int) (90 - 65 * what.power()) + r.nextInt(20);
        double a = r.nextDouble() * Math.PI * 2, far = 7 + r.nextDouble() * 26;
        BlockPos at = p.level()
                .getHeightmapPos(
                        Heightmap.Types.MOTION_BLOCKING,
                        BlockPos.containing(p.getX() + Math.cos(a) * far, 0, p.getZ() + Math.sin(a) * far));
        spot = Vec3.atBottomCenterOf(at);
        hits = age + FALL;
        JsonObject o = new JsonObject();
        o.add("meteor", json(List.of(spot)).get(0));
        dev.mce.runtime.net.MceNetwork.send(
                p, new dev.mce.runtime.net.PlayPayloads.Told("disaster", true, o.toString()));
    }

    private void harm(ServerPlayer p) {
        boolean out = p.level().canSeeSky(p.blockPosition().above());
        switch (what.kind()) {
            case BLIZZARD -> {
                if (out) p.setTicksFrozen(Math.min(p.getTicksRequiredToFreeze() + 40, p.getTicksFrozen() + 60));
            }
            case SAND, ASH -> {
                if (!out) return;
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, true, false));
                if (age % 60 == 0) p.hurt(p.damageSources().generic(), 1);
            }
            case STORM -> {
                if (out && p.getRandom().nextFloat() < 0.3f) {
                    p.push(p.getRandom().triangle(0, 0.35), 0.1, p.getRandom().triangle(0, 0.35));
                    p.hurtMarked = true;
                }
            }
            case QUAKE -> {
                if (p.onGround() && p.getRandom().nextFloat() < 0.25f + what.power() * 0.3f) {
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 24, 2, true, false));
                    p.hurt(p.damageSources().generic(), 1);
                }
            }
            default -> {}
        }
    }

    @Override
    protected List<Action> over() {
        return what.then();
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("age", age);
    }

    @Override
    protected void load(JsonObject o) {
        age = o.get("age").getAsInt();
    }
}
