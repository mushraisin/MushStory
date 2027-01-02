package dev.mce.runtime.scene;

import dev.mce.runtime.timeline.AnchorFrame;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Named scene anchors of a world (D1): position, yaw and dimension. Stored once per world in the
 * overworld data storage as {@code mce_anchors}. Set with {@code /mce anchor set <name>} (the
 * anchor block comes with the editor).
 */
public final class AnchorStore extends SavedData {
    public static final String NAME = "mce_anchors";
    static final int VERSION = 1;

    public record Anchor(ResourceKey<Level> dimension, double x, double y, double z, float yaw) {
        public CompoundTag write() {
            CompoundTag t = new CompoundTag();
            t.putString("dimension", dimension.location().toString());
            t.putDouble("x", x);
            t.putDouble("y", y);
            t.putDouble("z", z);
            t.putFloat("yaw", yaw);
            return t;
        }

        public AnchorFrame frame() {
            return new AnchorFrame(x, y, z, yaw);
        }
    }

    private final Map<String, Anchor> anchors = new TreeMap<>();
    private MinecraftServer server;

    public static AnchorStore get(MinecraftServer server) {
        AnchorStore store = server.overworld()
                .getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(AnchorStore::new, AnchorStore::load), NAME);
        store.server = server;
        return store;
    }

    public Optional<Anchor> find(String name) {
        return SceneActions.read(name).or(() -> Optional.ofNullable(anchors.get(name))).or(() -> {
            Optional<Anchor> world = Worlds.find(server, name);
            world.ifPresent(a -> put(name, a)); // the same place every time
            return world;
        });
    }

    public Map<String, Anchor> all() {
        return Map.copyOf(anchors);
    }

    public void put(String name, Anchor anchor) {
        anchors.put(name, anchor);
        setDirty();
    }

    public boolean remove(String name) {
        boolean removed = anchors.remove(name) != null;
        if (removed) setDirty();
        return removed;
    }

    private static AnchorStore load(CompoundTag tag, HolderLookup.Provider registries) {
        AnchorStore store = new AnchorStore();
        CompoundTag list = tag.getCompound("anchors");
        for (String name : list.getAllKeys()) {
            CompoundTag a = list.getCompound(name);
            ResourceLocation dim = ResourceLocation.tryParse(a.getString("dimension"));
            if (dim == null) continue;
            store.anchors.put(
                    name,
                    new Anchor(
                            ResourceKey.create(Registries.DIMENSION, dim),
                            a.getDouble("x"),
                            a.getDouble("y"),
                            a.getDouble("z"),
                            a.getFloat("yaw")));
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("schemaVersion", VERSION);
        CompoundTag list = new CompoundTag();
        anchors.forEach((name, a) -> list.put(name, a.write()));
        tag.put("anchors", list);
        return tag;
    }
}
