package dev.mce.runtime.stage;

import dev.mce.runtime.scene.AnchorStore;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** What the gates of a world are called (D231). Each is a place other gates, scenes and travels can lead to. */
public final class Gates extends SavedData {
    private static final String NAME = "mce_gates", MARK = "gate_";

    private final Map<String, String> names = new TreeMap<>();
    private int next = 1;

    static Gates get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Gates::new, Gates::load), NAME);
    }

    /** @return the name of the place before the new gate */
    static String add(ServerLevel level, Vec3 before, float yaw) {
        Gates all = get(level.getServer());
        AnchorStore places = AnchorStore.get(level.getServer());
        while (places.all().containsKey(MARK + all.next)) all.next++;
        String place = MARK + all.next;
        all.names.put(place, "");
        all.next++;
        all.setDirty();
        places.put(place, new AnchorStore.Anchor(level.dimension(), before.x, before.y, before.z, yaw));
        return place;
    }

    static void remove(MinecraftServer server, String place) {
        if (get(server).names.remove(place) == null) return;
        get(server).setDirty();
        AnchorStore.get(server).remove(place);
    }

    static void call(MinecraftServer server, String place, String name) {
        get(server).names.put(place, name);
        get(server).setDirty();
    }

    /** Empty when it is no gate or has no name. */
    static String label(MinecraftServer server, String place) {
        return get(server).names.getOrDefault(place, "");
    }

    private static Gates load(CompoundTag tag, HolderLookup.Provider registries) {
        Gates out = new Gates();
        out.next = Math.max(1, tag.getInt("next"));
        CompoundTag all = tag.getCompound("names");
        for (String k : all.getAllKeys()) out.names.put(k, all.getString(k));
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        names.forEach(all::putString);
        tag.put("names", all);
        tag.putInt("next", next);
        return tag;
    }
}
