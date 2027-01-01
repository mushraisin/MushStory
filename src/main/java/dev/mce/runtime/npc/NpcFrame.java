package dev.mce.runtime.npc;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.level.Level;

/** The body of a character in the world: how big it is, how it is turned, that nobody pushes it. */
public abstract class NpcFrame extends PathfinderMob {
    /** How wide and tall it is, for characters with a model of their own (D59). */
    private static final EntityDataAccessor<Float> WIDE =
            SynchedEntityData.defineId(NpcFrame.class, EntityDataSerializers.FLOAT);

    private static final EntityDataAccessor<Float> TALL =
            SynchedEntityData.defineId(NpcFrame.class, EntityDataSerializers.FLOAT);
    /** How a talk wants its body turned, else {@link NpcBody#FREE}. */
    private static final EntityDataAccessor<Float> BODY =
            SynchedEntityData.defineId(NpcFrame.class, EntityDataSerializers.FLOAT);

    private static final float DOOR = 1.95f;

    protected NpcFrame(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        lookControl = new NpcGaze(this);
        moveControl = new NpcSteps(this);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WIDE, 0.6f);
        builder.define(TALL, 1.8f);
        builder.define(BODY, NpcBody.FREE);
    }

    // --- size ---

    public void measure(float wide, float tall) {
        if (entityData.get(WIDE) == wide && entityData.get(TALL) == tall) return;
        entityData.set(WIDE, wide);
        entityData.set(TALL, tall);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (WIDE.equals(key) || TALL.equals(key)) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        float tall = entityData.get(TALL), wide = entityData.get(WIDE);
        // a tall person bows under a door instead of standing before it
        float box = wide < 0.8f && tall < 2.6f ? Math.min(tall, DOOR) : tall;
        return EntityDimensions.scalable(wide, box).withEyeHeight(tall * 0.9f);
    }

    /** How tall it looks; the box that bumps into things may be lower. */
    public float tall() {
        return entityData.get(TALL);
    }

    // --- turning ---

    float bodyTurn() {
        return entityData.get(BODY);
    }

    /** The body turns there and stays so whatever the head does. */
    public void turnBody(float yaw) {
        entityData.set(BODY, yaw);
    }

    /** The body follows the head and the way again. */
    public void freeBody() {
        entityData.set(BODY, NpcBody.FREE);
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new NpcBody(this);
    }

    // --- nobody pushes it, it never goes away by itself ---

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** The client draws the name itself, for every player their own ({@code unknownName}, D10). */
    @Override
    public boolean shouldShowName() {
        return false;
    }
}
