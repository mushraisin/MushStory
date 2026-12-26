package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.story.Travel;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The fire of a camp (D104): one that is there already, or one that is lit for as long as they sit. */
final class Hearth {
    ServerLevel level;
    /** The middle of its floor. */
    Vec3 at;
    /** The fire that was lit for this, and what was there before. */
    private BlockPos lit;

    private BlockState before;
    /** Where it is after the game was started anew. */
    private ResourceLocation dimension;

    private static boolean fire(BlockState s) {
        return s.is(BlockTags.CAMPFIRES) || s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE);
    }

    /** The floor someone can sit on, at most two blocks up or down. */
    static Vec3 floor(ServerLevel level, Vec3 at) {
        BlockPos b = BlockPos.containing(at.x, at.y + 0.1, at.z);
        for (int y : new int[] {0, 1, -1, 2, -2}) {
            BlockPos in = b.above(y);
            var here = level.getBlockState(in).getCollisionShape(level, in);
            var below = level.getBlockState(in.below()).getCollisionShape(level, in.below());
            if (!below.isEmpty() && (here.isEmpty() || here.max(Direction.Axis.Y) <= 0.5))
                return new Vec3(
                        at.x,
                        here.isEmpty()
                                ? in.getY() - 1 + below.max(Direction.Axis.Y)
                                : in.getY() + here.max(Direction.Axis.Y),
                        at.z);
        }
        return at;
    }

    /** Burns from now on: at the place of the author, else the nearest one, else before the player. */
    void burn(ServerPlayer p, Optional<Travel.Spot> spot) {
        level = spot.map(Travel.Spot::level).orElse(p.serverLevel());
        Vec3 near = spot.map(Travel.Spot::pos).orElse(p.position());
        BlockPos from = BlockPos.containing(near);
        var there = BlockPos.findClosestMatch(from, spot.isPresent() ? 2 : 6, 2, b -> fire(level.getBlockState(b)));
        if (there.isPresent()) at = Vec3.atBottomCenterOf(there.get());
        else light(spot.isPresent() ? near : Guests.place(p, 2.5));
        BlockPos block = BlockPos.containing(at);
        BlockState burns = level.getBlockState(block);
        if (burns.hasProperty(CampfireBlock.LIT) && !burns.getValue(CampfireBlock.LIT)) {
            before = burns;
            lit = block;
            level.setBlock(block, burns.setValue(CampfireBlock.LIT, true), 3);
        }
    }

    private void light(Vec3 on) {
        BlockPos b = BlockPos.containing(floor(level, on).add(0, 0.1, 0));
        BlockState there = level.getBlockState(b);
        at = Vec3.atBottomCenterOf(b);
        if (!there.canBeReplaced()) return;
        before = there;
        lit = b;
        level.setBlock(b, Blocks.CAMPFIRE.defaultBlockState(), 3);
    }

    /** What was there before is there again. */
    void out() {
        if (lit != null && level != null && fire(level.getBlockState(lit))) level.setBlock(lit, before, 3);
        lit = null;
    }

    /** The game had stopped while they sat here. */
    void left(ServerPlayer p) {
        if (lit == null || level != null) return;
        level = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        out();
        level = null;
    }

    void save(JsonObject o) {
        if (lit == null || level == null) return;
        o.addProperty("lit", lit.asLong());
        o.addProperty("in", level.dimension().location().toString());
        BlockState.CODEC.encodeStart(JsonOps.INSTANCE, before).result().ifPresent(b -> o.add("before", b));
    }

    void load(JsonObject o) {
        if (!o.has("before")) return;
        lit = BlockPos.of(o.get("lit").getAsLong());
        dimension = ResourceLocation.parse(o.get("in").getAsString());
        before = BlockState.CODEC
                .parse(JsonOps.INSTANCE, o.get("before"))
                .result()
                .orElse(Blocks.AIR.defaultBlockState());
    }
}
