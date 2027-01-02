package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Builds;
import dev.mce.runtime.terrain.Unstick;
import dev.mce.runtime.terrain.WaveLand;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** A saved place as the editor sees it (D280): where it is, its blocks, and whether it stands there now. */
final class BuildLook {
    /** More of them the editor only frames. */
    private static final int MOST = 8000;

    private BuildLook() {}

    /** @param of the file, the anchor or "-", and the offset as three numbers */
    private static Optional<Builds.Placed> placed(ServerPlayer p, String of) {
        String[] t = of.split(" ");
        return Builds.placed(
                p.server,
                ResourceLocation.parse(t[0]),
                t[1].equals("-") ? Optional.empty() : Optional.of(t[1]),
                new V3(Double.parseDouble(t[2]), Double.parseDouble(t[3]), Double.parseDouble(t[4])));
    }

    static JsonObject answer(ServerPlayer p, String of) {
        JsonObject out = new JsonObject();
        out.addProperty("of", of);
        placed(p, of).filter(b -> b.level() == p.level()).ifPresent(b -> {
            List<Builds.At> all = b.solid();
            if (all.isEmpty()) return;
            BlockPos low = all.stream().map(Builds.At::pos).reduce(BlockPos::min).orElseThrow(), high = all.stream().map(Builds.At::pos).reduce(BlockPos::max).orElseThrow();
            JsonArray room = new JsonArray(), blocks = new JsonArray();
            for (int v : new int[] {low.getX(), low.getY(), low.getZ(), high.getX() + 1, high.getY() + 1, high.getZ() + 1}) room.add(v);
            out.add("room", room);
            out.addProperty("size", all.size());
            out.addProperty("stands", stands(b));
            if (all.size() > MOST) return;
            for (Builds.At a : all) for (int v : new int[] {a.pos().getX(), a.pos().getY(), a.pos().getZ(), Block.getId(a.state())}) blocks.add(v);
            out.add("blocks", blocks);
        });
        return out;
    }

    private static boolean stands(Builds.Placed b) {
        long there = b.solid().stream().filter(a -> b.level().getBlockState(a.pos()).is(a.state().getBlock())).count();
        return there * 2 > b.solid().size();
    }

    /** The author puts it away until the story brings it, or back to work on it; the story does not know of it. */
    static String turn(ServerPlayer p, String of) {
        Builds.Placed b = placed(p, of).orElse(null);
        if (b == null || b.level() != p.level()) return "mce.editor.no_place";
        boolean away = stands(b);
        for (Builds.At a : b.solid()) {
            if (away) {
                if (!b.level().getBlockState(a.pos()).is(a.state().getBlock())) continue;
                Clearable.tryClear(b.level().getBlockEntity(a.pos()));
                b.level().setBlock(a.pos(), Blocks.AIR.defaultBlockState(), WaveLand.QUIET);
                continue;
            }
            b.level().setBlock(a.pos(), a.state(), WaveLand.QUIET);
            BlockEntity holder = a.inside().isEmpty() ? null : b.level().getBlockEntity(a.pos());
            if (holder != null) holder.loadWithComponents(a.inside().get(), b.level().registryAccess());
        }
        b.solid().stream().map(Builds.At::pos).map(AABB::new).reduce(AABB::minmax).filter(r -> !away).ifPresent(r -> Unstick.from(b.level(), r));
        return away ? "mce.editor.build_away" : "mce.editor.build_back";
    }
}
