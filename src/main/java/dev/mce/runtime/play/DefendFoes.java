package dev.mce.runtime.play;

import dev.mce.data.model.Defend;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** How the enemies of a defence behave (D270): to what is guarded, unless a player is in their way or has hit them. */
final class DefendFoes {
    /** So near a player is gone for, and so far they are let go. */
    private static final double SEES = 4.5, LOSES = 9;
    private static final int BEAT = 30, ANGRY = 100;

    private DefendFoes() {}

    static void dress(Mob m, ServerLevel level, Defend.Foe f) {
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.EVENT, null);
        m.setPersistenceRequired();
        f.item().flatMap(BuiltInRegistries.ITEM::getOptional).ifPresent(i -> {
            m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(i));
            m.setDropChance(EquipmentSlot.MAINHAND, 0);
        });
    }

    /** They would go for any player they see otherwise; asked again after the world was loaded. */
    static void minds(Mob m) {
        m.targetSelector.removeAllGoals(g -> !(g instanceof HurtByTargetGoal));
        m.setTarget(null);
        var far = m.getAttribute(Attributes.FOLLOW_RANGE); // a way is looked for only so far
        if (far != null && far.getBaseValue() < 64) far.setBaseValue(64);
    }

    private static ServerPlayer nearest(Mob m, DefendWar war, double far) {
        ServerPlayer best = null;
        for (ServerPlayer p : war.level.players()) {
            if (p.isCreative() || p.isSpectator() || p.isDeadOrDying()) continue;
            double d = m.distanceTo(p);
            if (d >= far) continue;
            far = d;
            best = p;
        }
        return best;
    }

    /** @return how much they take from what is guarded now */
    static float goes(Mob m, DefendWar war, int age) {
        if (m.isOnFire() && war.level.isDay() && war.level.canSeeSky(m.blockPosition())) m.clearFire(); // the day does not win it
        int n = age + m.getId();
        if (!war.guards()) {
            if (n % 10 == 0 && (m.getTarget() == null || !m.getTarget().isAlive())) m.setTarget(nearest(m, war, 96));
            return 0;
        }
        LivingEntity after = m.getTarget();
        boolean hit = m.getLastHurtByMob() != null && m.tickCount - m.getLastHurtByMobTimestamp() < ANGRY;
        if (after != null && (!after.isAlive() || m.distanceTo(after) > LOSES && !hit)) m.setTarget(after = null);
        if (after == null && n % 5 == 0) m.setTarget(after = nearest(m, war, SEES));
        double far = far(m, war), reach = 1.5 + m.getBbWidth() / 2;
        if (after != null && far > reach) return 0;
        if (far > reach) {
            if (n % 10 == 0) m.getNavigation().moveTo(war.place.x, war.place.y, war.place.z, 1);
            return 0;
        }
        Vec3 at = war.npc != null ? war.npc.getEyePosition() : war.place.add(0, 0.5, 0);
        m.getLookControl().setLookAt(at);
        m.getNavigation().stop();
        if (n % BEAT != 0) return 0;
        if (m instanceof Creeper) return bursts(m);
        m.swing(InteractionHand.MAIN_HAND, true);
        return m.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? (float) Math.max(1, m.getAttributeValue(Attributes.ATTACK_DAMAGE)) : 2;
    }

    private static double far(Mob m, DefendWar war) {
        double dx = m.getX() - war.place.x, dz = m.getZ() - war.place.z, flat = Math.sqrt(dx * dx + dz * dz);
        return Math.abs(m.getY() - war.place.y) > 3 ? flat + 3 : flat - 0.4;
    }

    /** What the author has built stays whole. */
    private static float bursts(Mob m) {
        ServerLevel in = (ServerLevel) m.level();
        in.sendParticles(ParticleTypes.EXPLOSION_EMITTER, m.getX(), m.getY(0.5), m.getZ(), 1, 0, 0, 0, 0);
        in.playSound(null, m.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2, 1);
        m.discard();
        return 20;
    }

    static void shown(List<Mob> all) {
        for (Mob m : all) m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
    }
}
