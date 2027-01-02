package dev.mce.runtime.physics;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** {@link Bodies} by the mod Sable. The only class that knows it; it is loaded only when that mod is there. */
final class SableBodies implements Bodies {
    /** How hard and how calm a spring is. */
    private static final double HARD = 90, CALM = 18;

    private static ServerSubLevel one(ServerLevel level, UUID id) {
        ServerSubLevelContainer all = SubLevelContainer.getContainer(level);
        return id != null && all != null && all.getSubLevel(id) instanceof ServerSubLevel s && !s.isRemoved() ? s : null;
    }

    private static SubLevelAccess any(Level level, UUID id) {
        if (id == null) return null;
        SubLevelContainer all = SubLevelContainer.getContainer(level);
        return all == null ? null : all.getSubLevel(id);
    }

    private static Vector3d of(Vec3 v) {
        return new Vector3d(v.x, v.y, v.z);
    }

    @Override
    public UUID make(ServerLevel level, List<BlockPos> blocks) {
        ServerSubLevel s = SubLevelAssemblyHelper.assembleBlocks(level, blocks.getFirst(), blocks, BoundingBox3i.from(blocks));
        return s == null ? null : s.getUniqueId();
    }

    @Override
    public boolean has(Level level, UUID id) {
        return level instanceof ServerLevel s ? one(s, id) != null : any(level, id) != null;
    }

    @Override
    public void remove(ServerLevel level, UUID id) {
        ServerSubLevel s = one(level, id);
        if (s == null) return;
        s.deleteAllEntities();
        SubLevelContainer.getContainer(level).removeSubLevel(s, SubLevelRemovalReason.REMOVED);
    }

    private static Pose3dc pose(SubLevelAccess s, float partial) {
        return s instanceof ClientSubLevelAccess c ? c.renderPose(partial) : s.logicalPose();
    }

    @Override
    public Vec3 out(Level level, UUID id, Vec3 own, float partial) {
        SubLevelAccess s = any(level, id);
        return s == null ? own : pose(s, partial).transformPosition(own);
    }

    @Override
    public Vec3 in(Level level, UUID id, Vec3 world) {
        SubLevelAccess s = any(level, id);
        return s == null ? world : s.logicalPose().transformPositionInverse(world);
    }

    @Override
    public Vec3 speed(ServerLevel level, UUID id) {
        ServerSubLevel s = one(level, id);
        if (s == null) return Vec3.ZERO;
        Vector3d v = RigidBodyHandle.of(s).getLinearVelocity(new Vector3d());
        return new Vec3(v.x, v.y, v.z);
    }

    @Override
    public double weight(ServerLevel level, UUID id) {
        ServerSubLevel s = one(level, id);
        return s == null ? 0 : s.getMassTracker().getMass();
    }

    @Override
    public void push(ServerLevel level, UUID id, Vec3 by, Vec3 turn) {
        ServerSubLevel s = one(level, id);
        if (s != null) RigidBodyHandle.of(s).addLinearAndAngularVelocity(of(by), of(turn));
    }

    @Override
    public Tie tie(ServerLevel level, UUID id, By how, Vec3 own, Vec3 to, Vec3 axis, double force) {
        ServerSubLevel s = one(level, id);
        if (s == null) return null;
        var pipeline = SubLevelContainer.getContainer(level).physicsSystem().getPipeline();
        PhysicsPipelineBody world = null;
        Set<ConstraintJointAxis> fast = EnumSet.noneOf(ConstraintJointAxis.class);
        if (how != By.SPRING) fast.addAll(List.of(ConstraintJointAxis.LINEAR));
        if (how == By.STIFF) fast.addAll(List.of(ConstraintJointAxis.ANGULAR));
        if (how == By.HINGE) { // a hinge of that mod itself cannot be moved, and a gate has to come out of its frame
            if (axis.x == 0) fast.add(ConstraintJointAxis.ANGULAR_X);
            if (axis.y == 0) fast.add(ConstraintJointAxis.ANGULAR_Y);
            if (axis.z == 0) fast.add(ConstraintJointAxis.ANGULAR_Z);
        }
        GenericConstraintHandle h = pipeline.addConstraint(world, s, new GenericConstraintConfiguration(of(to), of(own), new Quaterniond(), new Quaterniond(), fast));
        if (how == By.SPRING) {
            for (ConstraintJointAxis a : ConstraintJointAxis.LINEAR) h.setMotor(a, 0, HARD, CALM, force > 0, force);
            for (ConstraintJointAxis a : ConstraintJointAxis.ANGULAR) h.setMotor(a, 0, 0, CALM / 3, force > 0, force);
        }
        return new Held(h, () -> pipeline.wakeUp(s));
    }

    /** @param wakes what has lain still for a moment does not notice that its tie has moved */
    private record Held(PhysicsConstraintHandle h, Runnable wakes) implements Tie {
        @Override
        public void move(Vec3 to) {
            if (!(h instanceof GenericConstraintHandle g) || !g.isValid()) return;
            g.setFrame1(of(to), new Quaterniond());
            wakes.run();
        }

        @Override
        public boolean holds() {
            return h.isValid();
        }

        @Override
        public void cut() {
            if (h.isValid()) h.remove();
        }

        private static Vector3d of(Vec3 v) {
            return SableBodies.of(v);
        }
    }

    @Override
    public AABB room(Level level, UUID id) {
        SubLevelAccess s = any(level, id);
        return s == null ? null : s.boundingBox().toMojang();
    }

    @Override
    public UUID of(Level level, BlockPos at) {
        SubLevelAccess s = SableCompanion.INSTANCE.getContaining(level, at);
        return s == null ? null : s.getUniqueId();
    }
}
