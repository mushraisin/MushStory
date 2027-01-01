package dev.mce.runtime.stage;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.scene.AnchorStore;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/**
 * Locations: empty worlds beside the usual one, where an author builds what a cutscene needs (D214). Each is a place
 * with a name like any other, only far from everything; so whatever can happen at a place can happen there.
 */
public final class Stages extends SavedData {
    private static final String NAME = "mce_stages", BACK = "mce_stage_back";
    /** So far one is from the next; no view reaches that far. Whole region files belong to each. */
    static final int APART = 2048;
    /** The height of the floor where it is made here. */
    static final int FLOOR = 64;

    static final class Stage {
        final Ground ground;
        final int n;
        String label;
        double hour = 12;
        int weather;

        Stage(Ground ground, int n, String label) {
            this.ground = ground;
            this.n = n;
            this.label = label;
        }
    }

    private final Map<String, Stage> all = new LinkedHashMap<>();
    private int next;

    static Stages get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Stages::new, Stages::load), NAME);
    }

    static int middle(int n) {
        return n * APART;
    }

    /** Land of the game is taken where nobody has walked. */
    static int line(Ground g) {
        return g.land() ? 32 * APART : 0;
    }

    /** Their worlds are there before anybody comes in. */
    void open(MinecraftServer server) {
        all.values().forEach(s -> StageLevels.of(server, s.ground.level));
    }

    // --- what the editor asks for ---

    /** @param how {@code new}, {@code go}, {@code back}, {@code hour}, {@code weather}, {@code name} or {@code delete} */
    public static String answer(ServerPlayer p, String how, String text) {
        Stages in = get(p.server);
        String[] t = text.split(" ", 3);
        return switch (how) {
            case "new" -> in.make(p, Ground.valueOf(t[0]), t[1], t[2]);
            case "go" -> in.go(p, text);
            case "back" -> back(p);
            case "delete" -> in.delete(p.server, text);
            case "name" -> in.change(p, t[0], s -> s.label = text.substring(t[0].length() + 1));
            case "hour" -> in.change(p, t[0], s -> s.hour = Math.clamp(Double.parseDouble(t[1]), 0, 24));
            case "weather" -> in.change(p, t[0], s -> s.weather = Math.clamp(Integer.parseInt(t[1]), 0, 2));
            default -> "";
        };
    }

    public static JsonArray list(MinecraftServer server) {
        JsonArray out = new JsonArray();
        var scenes = MceServices.get().stories().current().scenes();
        get(server).all.forEach((name, s) -> {
            JsonObject o = new JsonObject();
            o.addProperty("id", name);
            o.addProperty("label", s.label);
            o.addProperty("ground", s.ground.name());
            o.addProperty("hour", s.hour);
            o.addProperty("weather", s.weather);
            JsonArray used = new JsonArray();
            scenes.forEach((id, d) -> {
                if (d.anchor().filter(name::equals).isPresent()) used.add(id.toString());
            });
            o.add("scenes", used);
            out.add(o);
        });
        return out;
    }

    /** What the author called it; empty for a place that is no location. */
    public static String label(MinecraftServer server, String anchor) {
        Stage s = get(server).all.get(anchor);
        return s == null ? Gates.label(server, anchor) : s.label;
    }

    private String make(ServerPlayer p, Ground ground, String wanted, String label) {
        AnchorStore anchors = AnchorStore.get(p.server);
        String name = wanted;
        for (int i = 2; anchors.find(name).isPresent() || all.containsKey(name); i++) name = wanted + "_" + i;
        if (ground == Ground.COPY && Ground.stage(p.level().dimension()) && at(p.serverLevel(), p.position()) == null)
            return "mce.editor.stage.nothing";
        ServerLevel level = StageLevels.of(p.server, ground.level);
        BlockPos at = null;
        while (at == null) at = place(level, ground, ++next);
        Stage s = new Stage(ground, next, label);
        if (ground == Ground.COPY) {
            at = new BlockPos(at.getX(), p.blockPosition().getY(), at.getZ());
            s.hour = Math.floorMod(p.level().getDayTime() + 6000, 24000L) / 1000.0;
            s.weather = p.level().isThundering() ? 2 : p.level().isRaining() ? 1 : 0;
            StageCopy.begin(p, level, at, name);
        }
        if (ground == Ground.EMPTY)
            for (BlockPos b : BlockPos.betweenClosed(at.offset(-4, -1, -4), at.offset(4, -1, 4)))
                level.setBlockAndUpdate(b, Blocks.SMOOTH_STONE.defaultBlockState());
        all.put(name, s);
        float yaw = Math.round(p.getYRot() / 90f) * 90f;
        anchors.put(name, new AnchorStore.Anchor(ground.level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw));
        setDirty();
        if (ground != Ground.COPY) go(p, name);
        return (ground == Ground.COPY ? "mce.editor.stage.copying:" : "mce.editor.stage.made:") + label;
    }

    /** Where one stands there first; null when there is no such land in this piece. */
    private static BlockPos place(ServerLevel level, Ground ground, int n) {
        int x = middle(n), z = line(ground);
        if (!ground.land()) return new BlockPos(x, FLOOR + 1, z);
        var source = level.getChunkSource();
        var random = source.randomState();
        BlockPos best = null;
        int flat = Integer.MAX_VALUE;
        for (int i = 0; i < 169 && flat > 3; i++) {
            int bx = x + (i % 13 - 6) * 96, bz = z + (i / 13 - 6) * 96;
            var biome = source.getGenerator().getBiomeSource().getNoiseBiome(bx >> 2, 18, bz >> 2, random.sampler());
            if (!ground.is(biome)) continue;
            int low = Integer.MAX_VALUE, high = 0;
            for (int k = 0; k < 5; k++) {
                int h = source.getGenerator()
                        .getBaseHeight(bx + (k % 2) * 16, bz + (k / 2) * 16, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
                low = Math.min(low, h);
                high = Math.max(high, h);
            }
            if (low < level.getSeaLevel() || high - low >= flat) continue;
            flat = high - low;
            best = new BlockPos(bx, 0, bz);
        }
        if (best == null) return null;
        level.getChunkAt(best);
        return new BlockPos(best.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, best.getX(), best.getZ()), best.getZ());
    }

    private String change(ServerPlayer p, String name, java.util.function.Consumer<Stage> how) {
        Stage s = all.get(name);
        if (s == null) return "mce.editor.stage.none";
        how.accept(s);
        setDirty();
        if (at(p.serverLevel(), p.position()) == s) air(p.serverLevel(), p.position());
        return "";
    }

    // --- coming and going ---

    /** The location around this spot. */
    private Stage at(ServerLevel level, Vec3 at) {
        for (Stage s : all.values())
            if (s.ground.level == level.dimension()
                    && Math.abs(at.x - middle(s.n)) < APART / 2.0
                    && Math.abs(at.z - line(s.ground)) < APART / 2.0) return s;
        return null;
    }

    /** Whether both spots are in one world: in the lands of the locations each is a world of its own. */
    public static boolean same(ServerLevel level, Vec3 a, Vec3 b) {
        if (!Ground.stage(level.dimension())) return true;
        Stages all = get(level.getServer());
        return all.at(level, a) == all.at(level, b);
    }

    /** The place where the location around this spot begins. */
    public static java.util.Optional<String> around(ServerLevel level, Vec3 at) {
        if (!Ground.stage(level.dimension())) return java.util.Optional.empty();
        Stages all = get(level.getServer());
        Stage s = all.at(level, at);
        return all.all.entrySet().stream().filter(e -> e.getValue() == s).map(Map.Entry::getKey).findFirst();
    }

    /** Before somebody is seen there: its own hour and weather. */
    public static void air(ServerLevel level, Vec3 at) {
        if (!Ground.stage(level.dimension())) return;
        Stage s = get(level.getServer()).at(level, at);
        if (s == null) return;
        level.setDayTime(Math.floorMod(Math.round(s.hour * 1000) - 6000, 24000L));
        level.setWeatherParameters(0, 0, s.weather > 0, s.weather > 1);
        level.setRainLevel(s.weather > 0 ? 1 : 0);
        level.setThunderLevel(s.weather > 1 ? 1 : 0);
        level.getServer().forceTimeSynchronization();
    }

    private String go(ServerPlayer p, String name) {
        AnchorStore.Anchor a = AnchorStore.get(p.server).find(name).orElse(null);
        ServerLevel to = a == null ? null : p.server.getLevel(a.dimension());
        if (to == null) return "mce.editor.stage.none";
        if (!Ground.stage(p.level().dimension())) {
            CompoundTag t = new CompoundTag();
            t.putString("in", p.level().dimension().location().toString());
            t.putDouble("x", p.getX());
            t.putDouble("y", p.getY());
            t.putDouble("z", p.getZ());
            t.putFloat("yaw", p.getYRot());
            p.getPersistentData().put(BACK, t);
        }
        Vec3 at = new Vec3(a.x(), a.y(), a.z());
        air(to, at);
        p.stopRiding();
        p.teleportTo(to, at.x, at.y, at.z, Set.of(), a.yaw(), 0);
        return "";
    }

    /** Where they came from; to where the world begins when nobody knows. */
    static String back(ServerPlayer p) {
        if (!Ground.stage(p.level().dimension())) return "";
        CompoundTag t = p.getPersistentData().getCompound(BACK);
        p.getPersistentData().remove(BACK);
        ResourceLocation in = ResourceLocation.tryParse(t.getString("in"));
        ServerLevel to = in == null ? null : p.server.getLevel(ResourceKey.create(Registries.DIMENSION, in));
        p.stopRiding();
        if (to != null && t.contains("x"))
            p.teleportTo(to, t.getDouble("x"), t.getDouble("y"), t.getDouble("z"), Set.of(), t.getFloat("yaw"), 0);
        else {
            Vec3 begin = p.server.overworld().getSharedSpawnPos().getBottomCenter();
            p.teleportTo(p.server.overworld(), begin.x, begin.y, begin.z, Set.of(), 0, 0);
        }
        return "";
    }

    private String delete(MinecraftServer server, String name) {
        Stage s = all.remove(name);
        if (s == null) return "mce.editor.stage.none";
        setDirty();
        StageCopy.stop(name);
        AnchorStore.get(server).remove(name);
        for (ServerPlayer p : java.util.List.copyOf(server.getPlayerList().getPlayers()))
            if (here(s, p.level().dimension().location().toString(), p.getX(), p.getZ())) {
                MceServices.get().scenes().stop(p);
                back(p);
            }
        for (var e : NpcPlaces.list(server)) {
            JsonObject o = e.getAsJsonObject();
            if (here(s, o.get("in").getAsString(), o.get("x").getAsDouble(), o.get("z").getAsDouble()))
                NpcPlaces.leave(server, UUID.fromString(o.get("who").getAsString()));
        }
        StageLevels.gone(server, s.ground, s.n);
        return "mce.editor.stage.deleted:" + s.label;
    }

    private static boolean here(Stage s, String in, double x, double z) {
        return s.ground.level.location().toString().equals(in)
                && Math.abs(x - middle(s.n)) < APART / 2.0
                && Math.abs(z - line(s.ground)) < APART / 2.0;
    }

    // --- the file ---

    private static Stages load(CompoundTag tag, HolderLookup.Provider registries) {
        Stages out = new Stages();
        out.next = tag.getInt("next");
        for (Tag e : tag.getList("stages", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            Stage s = new Stage(Ground.valueOf(t.getString("ground")), t.getInt("n"), t.getString("label"));
            s.hour = t.getDouble("hour");
            s.weather = t.getInt("weather");
            out.all.put(t.getString("name"), s);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        all.forEach((name, s) -> {
            CompoundTag t = new CompoundTag();
            t.putString("name", name);
            t.putString("ground", s.ground.name());
            t.putInt("n", s.n);
            t.putString("label", s.label);
            t.putDouble("hour", s.hour);
            t.putInt("weather", s.weather);
            list.add(t);
        });
        tag.put("stages", list);
        tag.putInt("next", next);
        return tag;
    }
}
