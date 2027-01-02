package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.timeline.AnchorFrame;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Places of a story saved as files of structure blocks, {@code <story>:mce/builds/<name>.nbt} (D90). They remember where
 * they stood from their anchor, so they come to the same spot of any other one.
 */
public final class Builds {
    public static final String DIR = "mce/builds/", END = ".nbt";
    /** Blocks of a place at most. */
    public static final int MOST = 64 * 64 * 24;

    /** @param at the middle of the block in the space of the anchor */
    public record Put(V3 at, BlockState state, Optional<CompoundTag> inside) {}

    /** @param home the anchor as it was when it was saved */
    public record Plan(List<Put> blocks, AnchorFrame home, ResourceLocation level) {
        /** How its blocks turn at an anchor that looks elsewhere. */
        public Rotation turned(float now) {
            return switch (Math.floorMod(Math.round((now - home.yaw()) / 90), 4)) {
                case 1 -> Rotation.CLOCKWISE_90;
                case 2 -> Rotation.CLOCKWISE_180;
                case 3 -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
        }
    }

    /** One of its blocks where it comes in the world. */
    public record At(BlockPos pos, BlockState state, Optional<CompoundTag> inside) {}

    /** @param all its empty space as well */
    public record Placed(ServerLevel level, List<At> all) {
        public List<At> solid() {
            return all.stream().filter(a -> !a.state.isAir()).toList();
        }
    }

    /** Where all of it comes; nothing when the file, the anchor or the world is not there. */
    public static Optional<Placed> placed(MinecraftServer server, ResourceLocation id, Optional<String> by, V3 offset) {
        Plan plan = read(server, id).orElse(null);
        AnchorStore.Anchor a = by.flatMap(AnchorStore.get(server)::find).orElse(null);
        if (plan == null || by.isPresent() && a == null) return Optional.empty();
        ServerLevel level = server.getLevel(a == null ? ResourceKey.create(Registries.DIMENSION, plan.level()) : a.dimension());
        if (level == null) return Optional.empty();
        AnchorFrame f = a == null ? plan.home() : straight(a.frame());
        Rotation turn = plan.turned(f.yaw());
        List<At> out = new ArrayList<>();
        for (Put b : plan.blocks()) {
            V3 w = f.toWorld(b.at().add(offset));
            out.add(new At(BlockPos.containing(w.x(), w.y(), w.z()), b.state().rotate(turn), b.inside()));
        }
        return Optional.of(new Placed(level, out));
    }

    private Builds() {}

    static boolean is(String path) {
        return path.startsWith(DIR) && path.endsWith(END) && !path.contains("..");
    }

    /** The anchor as it counts for blocks: turned by whole quarters. */
    public static AnchorFrame straight(AnchorFrame f) {
        return new AnchorFrame(f.x(), f.y(), f.z(), Math.round(f.yaw() / 90) * 90f);
    }

    /** Writes all blocks between two corners, air too. */
    public static void save(ServerLevel level, ResourceLocation id, BlockPos a, BlockPos b, AnchorStore.Anchor at)
            throws IOException {
        AnchorFrame anchor = straight(at.frame());
        BlockPos from = BlockPos.min(a, b),
                size = BlockPos.max(a, b).subtract(from).offset(1, 1, 1);
        if ((long) size.getX() * size.getY() * size.getZ() > MOST) throw new IOException("the place is too large");
        StructureTemplate t = new StructureTemplate();
        t.fillFromWorld(level, from, size, false, null);
        CompoundTag tag = t.save(new CompoundTag()), own = new CompoundTag();
        own.putDouble("x", from.getX() + 0.5 - anchor.x());
        own.putDouble("y", from.getY() - anchor.y());
        own.putDouble("z", from.getZ() + 0.5 - anchor.z());
        own.putFloat("yaw", anchor.yaw());
        own.putString("level", at.dimension().location().toString());
        own.putDouble("ax", anchor.x());
        own.putDouble("ay", anchor.y());
        own.putDouble("az", anchor.z());
        tag.put("mce", own);
        Path file = StoryManager.workspaceRoot(level.getServer())
                .resolve(id.getNamespace())
                .resolve("data")
                .resolve(id.getNamespace())
                .resolve(id.getPath());
        Files.createDirectories(file.getParent());
        var out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        Files.write(file, out.toByteArray());
    }

    public static Optional<Plan> read(MinecraftServer server, ResourceLocation id) {
        if (!is(id.getPath())) return Optional.empty();
        return StoryAssets.find(server, id).flatMap(data -> {
            try {
                return Optional.of(plan(
                        NbtIo.readCompressed(new ByteArrayInputStream(data), NbtAccounter.create(64L << 20)),
                        server.registryAccess()));
            } catch (IOException | RuntimeException e) {
                return Optional.empty();
            }
        });
    }

    private static Plan plan(CompoundTag tag, HolderLookup.Provider all) {
        var blocks = all.lookupOrThrow(Registries.BLOCK);
        ListTag colors = tag.getList("palette", Tag.TAG_COMPOUND);
        List<BlockState> states = new ArrayList<>();
        for (int i = 0; i < colors.size(); i++) states.add(NbtUtils.readBlockState(blocks, colors.getCompound(i)));
        CompoundTag own = tag.getCompound("mce");
        AnchorFrame zero = new AnchorFrame(0, 0, 0, own.getFloat("yaw"));
        List<Put> out = new ArrayList<>();
        ListTag list = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag b = list.getCompound(i);
            ListTag p = b.getList("pos", Tag.TAG_INT);
            V3 at = zero.toLocal(new V3(
                    own.getDouble("x") + p.getInt(0),
                    own.getDouble("y") + p.getInt(1) + 0.5,
                    own.getDouble("z") + p.getInt(2)));
            out.add(new Put(
                    at,
                    states.get(b.getInt("state")),
                    b.contains("nbt") ? Optional.of(b.getCompound("nbt")) : Optional.empty()));
        }
        AnchorFrame home =
                new AnchorFrame(own.getDouble("ax"), own.getDouble("ay"), own.getDouble("az"), own.getFloat("yaw"));
        return new Plan(out, home, ResourceLocation.parse(own.getString("level")));
    }

    /** All of all stories, for the lists of the editor. */
    public static JsonArray list(MinecraftServer server) {
        TreeSet<String> ids = new TreeSet<>();
        server.getResourceManager()
                .listResources(DIR.substring(0, DIR.length() - 1), rl -> is(rl.getPath()))
                .keySet()
                .forEach(id -> ids.add(id.toString()));
        Path root = StoryManager.workspaceRoot(server);
        if (Files.isDirectory(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                files.map(f -> root.relativize(f).toString().replace('\\', '/').split("/", 4))
                        .filter(p -> p.length == 4 && p[1].equals("data") && is(p[3]))
                        .forEach(p -> ids.add(p[2] + ":" + p[3]));
            } catch (IOException | java.io.UncheckedIOException e) {
                // the list is only a help; the places of the packs are still in it
            }
        }
        JsonArray out = new JsonArray();
        ids.forEach(id -> {
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            o.addProperty("label", id.substring(id.lastIndexOf('/') + 1, id.length() - END.length()));
            out.add(o);
        });
        return out;
    }
}
