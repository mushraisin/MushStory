package dev.mce.runtime.power;

import dev.mce.data.model.Gun;
import dev.mce.runtime.stage.Puffs;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/** What a large weapon shoots (D283): a bolt that stays where it strikes, or a ball that bursts. */
public final class Shot extends Projectile {
    private static final EntityDataAccessor<String> LOOK = SynchedEntityData.defineId(Shot.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> STUCK = SynchedEntityData.defineId(Shot.class, EntityDataSerializers.BOOLEAN);
    /** It falls much slower than an arrow: it is aimed at things far away. */
    private static final double FALLS = 0.012;
    /** Ticks it flies, and ticks it is seen where it has struck. */
    private static final int FLIES = 200, STAYS = 120;

    private Gun gun;
    private int rests;

    public Shot(EntityType<? extends Shot> type, Level level) {
        super(type, level);
    }

    void begin(ServerPlayer by, Gun g, Vec3 from, Vec3 way) {
        gun = g;
        setOwner(by);
        entityData.set(LOOK, g.look());
        setPos(from);
        setDeltaMovement(way);
        ProjectileUtil.rotateTowardsMovement(this, 1);
        yRotO = getYRot();
        xRotO = getXRot();
    }

    public String look() {
        return entityData.get(LOOK);
    }

    public boolean stuck() {
        return entityData.get(STUCK);
    }

    /** How many blows of a hand it is for a thing of a scene. */
    public int blows() {
        return gun == null ? 1 : gun.blows();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(LOOK, "ballista");
        b.define(STUCK, false);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean shouldRenderAtSqrDistance(double far) {
        return far < 192 * 192;
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return e instanceof LivingEntity l && Guns.takes(l);
    }

    @Override
    public void tick() {
        super.tick();
        if (stuck()) {
            setDeltaMovement(Vec3.ZERO);
            if (!level().isClientSide && ++rests > STAYS) discard();
            return;
        }
        if (!level().isClientSide && (gun == null || tickCount > FLIES)) {
            discard();
            return;
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS) {
            if (level().isClientSide) {
                setPos(hit.getLocation()); // the server says what comes of it
                return;
            }
            if (!EventHooks.onProjectileImpact(this, hit)) {
                lands(hit.getLocation(), hit instanceof EntityHitResult e && e.getEntity() instanceof LivingEntity l ? l : null, false);
                return;
            }
        }
        setPos(position().add(getDeltaMovement()));
        setDeltaMovement(getDeltaMovement().add(0, -FALLS, 0));
        ProjectileUtil.rotateTowardsMovement(this, 1);
    }

    /** @param thing it has struck a thing of a scene, which has had its blow already */
    public void lands(Vec3 at, LivingEntity met, boolean thing) {
        if (!(level() instanceof ServerLevel level) || gun == null || isRemoved()) return;
        ServerPlayer by = getOwner() instanceof ServerPlayer p ? p : null;
        if (met != null) met.hurt(damageSources().mobProjectile(this, by), (float) gun.harm());
        if (gun.burst() > 0) {
            Guns.bursts(level, by, at, gun, met, thing);
            level.broadcastEntityEvent(this, (byte) 3);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 4, 0.9f);
            Puffs.send(level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0, 0);
            Puffs.send(level, ParticleTypes.LARGE_SMOKE, at, 30, gun.burst() / 4, gun.burst() / 5, 0.03);
            Puffs.send(level, ParticleTypes.FLAME, at, 20, gun.burst() / 5, gun.burst() / 6, 0.05);
            discard();
            return;
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_HIT_GROUND, SoundSource.BLOCKS, 2, 0.8f);
        if (met != null || thing) {
            discard();
            return;
        }
        Vec3 way = getDeltaMovement().normalize();
        setPos(at.subtract(way.scale(0.35)));
        entityData.set(STUCK, true);
        setDeltaMovement(Vec3.ZERO);
        hasImpulse = true;
    }
}
