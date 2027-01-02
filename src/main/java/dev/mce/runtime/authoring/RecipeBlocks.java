package dev.mce.runtime.authoring;

import com.google.common.collect.Iterables;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Builds;
import dev.mce.runtime.timeline.AnchorFrame;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The blocks a ready recipe of the editor comes with (D279): put before the author, only where nothing stands. */
final class RecipeBlocks {
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private RecipeBlocks() {}

    /**
     * @param of the story and the place, "story:place"
     * @param recipe its name; "builds" are boxes counted from the place: forward, up, right. Those of "waits" are kept
     *     as a building of the story that comes later ({@code <story>:mce/builds/<place>.nbt}, D280)
     */
    static String put(ServerPlayer p, String of, String recipe) throws IOException {
        String story = of.substring(0, of.indexOf(':')), anchor = of.substring(of.indexOf(':') + 1);
        if (!anchor.matches("[a-z0-9_.-]+") || !recipe.matches("[a-z_]+")) throw new IOException("bad name");
        ServerLevel level = p.serverLevel();
        AnchorFrame f = new AnchorFrame(p.getBlockX() + 0.5, p.getBlockY(), p.getBlockZ() + 0.5, Math.round(p.getYRot() / 90f) * 90f);
        int[] low = {0, 0, 0}, high = {0, 0, 0};
        if (dev.mce.runtime.save.TrialWorld.of(p.server).isPresent()) return "mce.editor.trial.blocks"; // they would be lost with the trial
        boolean free = true;
        JsonObject made = read(recipe);
        Map<BlockPos, BlockState> all = blocks(p, f, made.getAsJsonArray("builds"), low, high);
        Map<BlockPos, BlockState> waits = made.has("waits") ? blocks(p, f, made.getAsJsonArray("waits"), low, high) : Map.of();
        for (BlockPos at : Iterables.concat(all.keySet(), waits.keySet()))
            if (!level.isLoaded(at) || level.isOutsideBuildHeight(at) || level.getBlockEntity(at) != null || level.getBlockState(at).getDestroySpeed(level, at) < 0) {
                free = false;
                break;
            }
        for (int x = 1; x <= high[0] && free; x++)
            for (int y = 0; y <= high[1] && free; y++)
                for (int z = low[2]; z <= high[2] && free; z++) free = level.getBlockState(at(f, x, y, z)).canBeReplaced();
        if (!free) return "mce.editor.recipe_room:" + high[0] + " x " + (high[2] - low[2] + 1);
        set(level, all);
        AnchorStore.Anchor place = new AnchorStore.Anchor(level.dimension(), f.x(), f.y(), f.z(), f.yaw());
        AnchorStore.get(p.server).put(anchor, place);
        if (!waits.isEmpty()) {
            Map<BlockPos, BlockState> before = new LinkedHashMap<>();
            waits.keySet().forEach(at -> before.put(at, level.getBlockState(at)));
            set(level, waits);
            BlockPos a = waits.keySet().stream().reduce(BlockPos::min).orElseThrow(), b = waits.keySet().stream().reduce(BlockPos::max).orElseThrow();
            Builds.save(level, ResourceLocation.fromNamespaceAndPath(story, Builds.DIR + anchor + Builds.END), a, b, place);
            before.forEach((at, s) -> level.setBlock(at, s, QUIET));
        }
        return "mce.editor.anchor_set:" + anchor;
    }

    /**
     * Those who live there come, when all of the recipe is saved.
     *
     * @param recipe its "stands" are rows of who, where and how many degrees they look aside from the way of the place
     */
    static String people(ServerPlayer p, String of, String recipe) throws IOException {
        String story = of.substring(0, of.indexOf(':')), anchor = of.substring(of.indexOf(':') + 1);
        if (!recipe.matches("[a-z_]+")) throw new IOException("bad name");
        AnchorStore.Anchor place = AnchorStore.get(p.server).find(anchor).orElseThrow(() -> new IOException("no place " + anchor));
        int n = 0;
        for (JsonElement e : read(recipe).getAsJsonArray("stands")) {
            JsonArray row = e.getAsJsonArray(), at = row.get(1).getAsJsonArray();
            V3 to = place.frame().toWorld(new V3(at.get(0).getAsDouble(), at.get(1).getAsDouble(), at.get(2).getAsDouble()));
            var id = ResourceLocation.fromNamespaceAndPath(story, row.get(0).getAsString().replace("ID", anchor));
            NpcPlaces.put(p, id, new Vec3(to.x(), to.y(), to.z()), place.yaw() + row.get(2).getAsFloat());
            n++;
        }
        return "mce.editor.stands.all:" + n;
    }

    private static void set(ServerLevel level, Map<BlockPos, BlockState> all) {
        all.forEach((at, s) -> level.setBlock(at, s, QUIET));
        all.forEach((at, s) -> { // fences, walls and panes hold on to each other
            if (s.is(BlockTags.LEAVES)) return; // they would begin to fall off
            BlockState joined = Block.updateFromNeighbourShapes(s, level, at);
            if (joined != s && !joined.isAir()) level.setBlock(at, joined, QUIET);
        });
    }

    private static Map<BlockPos, BlockState> blocks(ServerPlayer p, AnchorFrame f, JsonArray boxes, int[] low, int[] high) throws IOException {
        Map<BlockPos, BlockState> all = new LinkedHashMap<>();
        ServerLevel level = p.serverLevel();
        for (JsonElement e : boxes) {
            JsonArray b = e.getAsJsonArray();
            int[] n = new int[6];
            for (int i = 0; i < 6; i++) n[i] = b.get(i).getAsInt();
            BlockState state = state(level, b.get(6).getAsString()).rotate(level, p.blockPosition(), Rotation.values()[Math.floorMod(Math.round((f.yaw() + 90) / 90), 4)]);
            for (int i = 0; i < 3; i++) {
                low[i] = Math.min(low[i], n[i]);
                high[i] = Math.max(high[i], n[i + 3]);
            }
            for (int x = n[0]; x <= n[3]; x++)
                for (int y = n[1]; y <= n[4]; y++) for (int z = n[2]; z <= n[5]; z++) all.put(at(f, x, y, z), state);
        }
        return all;
    }

    private static BlockPos at(AnchorFrame f, int x, int y, int z) {
        V3 w = f.toWorld(new V3(x, y, z));
        return BlockPos.containing(w.x(), w.y() + 1e-4, w.z());
    }

    private static JsonObject read(String recipe) throws IOException {
        var in = RecipeBlocks.class.getResourceAsStream("/assets/mce/recipes/" + recipe + ".json");
        if (in == null) throw new IOException("no such recipe");
        try (var r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    private static BlockState state(ServerLevel level, String text) throws IOException {
        try {
            return BlockStateParser.parseForBlock(level.holderLookup(Registries.BLOCK), text, false).blockState();
        } catch (CommandSyntaxException e) {
            throw new IOException(e.getMessage());
        }
    }
}
