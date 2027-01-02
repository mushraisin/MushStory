package dev.mce.runtime.authoring;

import dev.mce.data.model.Errand;
import dev.mce.runtime.npc.Uses;
import dev.mce.runtime.save.TrialWorld;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Builds;
import java.io.IOException;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Places of the world a story uses: anchors, and pieces of it saved with all their blocks (D90). */
public final class PlaceFiles {
    /** An anchor farther away has nothing to do with the place. */
    private static final double NEAR = 96;

    private PlaceFiles() {}

    static String anchor(ServerPlayer p, String name) {
        AnchorStore.get(p.server)
                .put(
                        name,
                        new AnchorStore.Anchor(
                                p.level().dimension(),
                                p.getBlockX() + 0.5,
                                p.getY(),
                                p.getBlockZ() + 0.5,
                                Math.round(p.getYRot() / 90f) * 90f));
        TrialWorld.place(p.server, name);
        return "mce.editor.anchor_set:" + name;
    }

    /** A place of its own where another one is, in whatever world that lies. */
    static String anchor(ServerPlayer p, String name, String like) {
        if (like.isEmpty() || !like.startsWith("=")) return anchor(p, name);
        AnchorStore all = AnchorStore.get(p.server);
        return all.find(like.substring(1))
                .map(a -> {
                    all.put(name, a);
                    TrialWorld.place(p.server, name);
                    return "mce.editor.anchor_set:" + name;
                })
                .orElse("mce.editor.stage.none");
    }

    /** Puts the author before a block, looking at it (D142). */
    static void go(ServerPlayer p, String text) {
        String[] t = text.split(" ");
        BlockPos to = new BlockPos(Integer.parseInt(t[0]), Integer.parseInt(t[1]), Integer.parseInt(t[2]));
        ServerLevel level = p.serverLevel();
        level.getChunkAt(to);
        Vec3 at = Uses.before(level, to, Errand.How.USE, p.position()), way = to.getCenter().subtract(at.add(0, 1.62, 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        p.teleportTo(level, at.x, at.y, at.z, yaw, (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
    }

    /** @param text the id of the file, six numbers of the corners and the anchor or "-" */
    static String save(ServerPlayer p, String text) throws IOException {
        String[] t = text.split(" ");
        int[] n = new int[6];
        for (int i = 0; i < 6; i++) n[i] = Integer.parseInt(t[i + 1]);
        ResourceLocation id = ResourceLocation.parse(t[0]);
        save(p.serverLevel(), id, new BlockPos(n[0], n[1], n[2]), new BlockPos(n[3], n[4], n[5]), t[7]);
        return "mce.editor.place_saved:"
                + id.getPath().substring(Builds.DIR.length(), id.getPath().length() - Builds.END.length());
    }

    /** @param anchor what the place is counted from; "-" for the nearest one */
    public static void save(ServerLevel level, ResourceLocation id, BlockPos a, BlockPos b, String anchor)
            throws IOException {
        if (!id.getPath().matches("mce/builds/[a-z0-9_.-]+\\.nbt")) throw new IOException("bad name");
        for (BlockPos c : new BlockPos[] {a, b})
            if (!level.isLoaded(c) || level.isOutsideBuildHeight(c)) throw new IOException("the place is not loaded");
        BlockPos low = BlockPos.min(a, b);
        Vec3i size = BlockPos.max(a, b).subtract(low);
        Vec3 middle = new Vec3(
                Math.floor(low.getX() + size.getX() / 2.0) + 0.5,
                low.getY(),
                Math.floor(low.getZ() + size.getZ() / 2.0) + 0.5);
        AnchorStore all = AnchorStore.get(level.getServer());
        AnchorStore.Anchor of = all.find(anchor)
                .filter(x -> x.dimension() == level.dimension())
                .or(() -> all.all().values().stream()
                        .filter(x -> x.dimension() == level.dimension())
                        .filter(x -> middle.distanceTo(new Vec3(x.x(), x.y(), x.z())) < NEAR)
                        .min(Comparator.comparingDouble(x -> middle.distanceTo(new Vec3(x.x(), x.y(), x.z())))))
                .orElseGet(() -> new AnchorStore.Anchor(level.dimension(), middle.x, middle.y, middle.z, 0));
        Builds.save(level, id, a, b, of);
    }
}
