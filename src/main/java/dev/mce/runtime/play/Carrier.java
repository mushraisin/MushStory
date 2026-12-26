package dev.mce.runtime.play;

import dev.mce.data.model.Own;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Carries somebody along a way and looks like any entity (D84), so a dragon or a cart of a mod does too. */
public final class Carrier extends Entity {
    private static final EntityDataAccessor<String> WHAT =
            SynchedEntityData.defineId(Carrier.class, EntityDataSerializers.STRING);
    /** Below a rope: the hands are on it. */
    private static final double HANG = -2.15;

    private boolean free;
    private Entity shown;
    private int steps;
    private double toX, toY, toZ;
    private float toYaw, toPitch;

    public Carrier(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    void shows(String what) {
        entityData.set(WHAT, what);
    }

    public boolean rope() {
        return entityData.get(WHAT).equals(Own.Ride.ROPE);
    }

    double hang() {
        return rope() ? HANG : 0;
    }

    /** Who rides may get off now. */
    void free() {
        free = true;
    }

    public boolean holds(Entity who) {
        return !free && !isRemoved() && who.isAlive() && !who.isRemoved();
    }

    private EntityType<?> type() {
        ResourceLocation id = ResourceLocation.tryParse(entityData.get(WHAT));
        return id == null || rope()
                ? null
                : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    /** What it looks like; only for the client. */
    public Entity shown() {
        EntityType<?> t = type();
        if (shown == null && t != null) shown = t.create(level());
        return shown;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(WHAT, "");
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
    protected boolean canAddPassenger(Entity who) {
        return getPassengers().size() < 2;
    }

    @Override
    public boolean shouldRiderSit() {
        return !rope();
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity who, EntityDimensions own, float scale) {
        EntityType<?> t = type();
        Vec3 seat = t == null
                ? Vec3.ZERO
                : t.getDimensions().attachments().getClamped(EntityAttachment.PASSENGER, 0, getYRot());
        int i = getPassengers().indexOf(who);
        double back = getPassengers().size() < 2 ? 0 : i == 0 ? -0.35 : 0.65;
        return seat.add(Vec3.directionFromRotation(0, getYRot() + 180).scale(back));
    }

    @Override
    protected void positionRider(Entity who, MoveFunction move) {
        super.positionRider(who, move);
        if (who instanceof LivingEntity l && !(who instanceof net.minecraft.world.entity.player.Player)) {
            l.setYRot(getYRot());
            l.setYBodyRot(getYRot());
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        toX = x;
        toY = y;
        toZ = z;
        toYaw = yaw;
        toPitch = pitch;
        this.steps = 3;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (getPassengers().isEmpty() && tickCount > 40) discard();
            return;
        }
        double fx = getX(), fy = getY(), fz = getZ();
        float was = getYRot();
        if (steps > 0) {
            lerpPositionAndRotationStep(steps, toX, toY, toZ, toYaw, toPitch);
            steps--;
        }
        float turn = Mth.wrapDegrees(getYRot() - was);
        // the eyes turn with it, as on a cart one looks ahead
        for (Entity e : getPassengers()) {
            if (!(e instanceof net.minecraft.world.entity.player.Player p) || !p.isLocalPlayer()) continue;
            p.setYRot(p.getYRot() + turn);
            p.setYHeadRot(p.getYRot());
        }
        alive(Math.sqrt(distanceToSqr(fx, fy, fz)));
    }

    /** Legs and wings go although nobody lives in it. */
    private void alive(double went) {
        Entity s = shown();
        if (s == null) return;
        s.tickCount++;
        s.xo = s.xOld = xo;
        s.yo = s.yOld = yo;
        s.zo = s.zOld = zo;
        s.setPos(position());
        s.yRotO = yRotO;
        s.setYRot(getYRot());
        if (s instanceof LivingEntity l) {
            l.yBodyRotO = l.yHeadRotO = yRotO;
            l.yBodyRot = l.yHeadRot = getYRot();
            l.walkAnimation.update((float) Math.min(1, went * 3), 0.4f);
        }
        if (s instanceof EnderDragon d) { // it takes its turn from where it has been
            d.oFlapTime = d.flapTime;
            d.flapTime += 0.06f;
            d.posPointer = 0;
            for (double[] p : d.positions) {
                p[0] = getYRot() + 180;
                p[1] = getY();
            }
        }
    }
}
