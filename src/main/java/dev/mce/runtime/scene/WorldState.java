package dev.mce.runtime.scene;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ServerLevelData;

/**
 * Applies a scene's world keys (time, weather, blocks) and remembers what was there before, so
 * the world can be restored when the scene ends (ARCHITECTURE §3 WorldStateService).
 */
final class WorldState {
    private static final int WEATHER_TICKS = 6000;

    private final ServerLevel level;
    private final AnchorFrame frame;
    private final BiConsumer<String, String> warn;
    private Long dayTime;
    private int[] weather; // clear, rain, raining, thundering
    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();

    WorldState(ServerLevel level, AnchorFrame frame, BiConsumer<String, String> warn) {
        this.level = level;
        this.frame = frame;
        this.warn = warn;
    }

    void apply(TrackKey.World key) {
        switch (key) {
            case TrackKey.Time t -> {
                if (dayTime == null) dayTime = level.getDayTime();
                long day = level.getDayTime() / 24000L * 24000L;
                level.setDayTime(day + t.time());
            }
            case TrackKey.WeatherKey w -> {
                if (weather == null) weather = snapshotWeather();
                switch (w.weather()) {
                    case CLEAR -> level.setWeatherParameters(WEATHER_TICKS, 0, false, false);
                    case RAIN -> level.setWeatherParameters(0, WEATHER_TICKS, true, false);
                    case THUNDER -> level.setWeatherParameters(0, WEATHER_TICKS, true, true);
                }
            }
            case TrackKey.Block b -> {
                var world = frame.toWorld(b.pos());
                BlockPos pos = BlockPos.containing(world.x(), world.y(), world.z());
                try {
                    BlockState state = BlockStateParser.parseForBlock(
                                    level.holderLookup(Registries.BLOCK), b.block(), false)
                            .blockState()
                            .rotate(frame.turn());
                    blocks.putIfAbsent(pos.immutable(), level.getBlockState(pos));
                    level.setBlock(pos, state, Block.UPDATE_ALL);
                } catch (CommandSyntaxException e) {
                    warn.accept("bad_block_state", b.block() + ": " + e.getMessage());
                }
            }
        }
    }

    void particle(TrackKey.Particle p) {
        var type = BuiltInRegistries.PARTICLE_TYPE.get(p.particle());
        if (!(type instanceof SimpleParticleType simple)) {
            warn.accept("particle_type", p.particle() + " needs options; only simple particles play in scenes");
            return;
        }
        var w = frame.toWorld(p.pos());
        dev.mce.runtime.stage.Puffs.send(level, simple, new net.minecraft.world.phys.Vec3(w.x(), w.y(), w.z()), p.count(), p.spread(), p.spread(), 0);
    }

    private int[] snapshotWeather() {
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        return new int[] {
            data.getClearWeatherTime(), data.getRainTime(), data.isRaining() ? 1 : 0, data.isThundering() ? 1 : 0
        };
    }

    /** Puts time, weather and touched blocks back; blocks in reverse order of change. */
    void restore() {
        if (dayTime != null) level.setDayTime(dayTime);
        if (weather != null) weather(weather);
        var entries = new java.util.ArrayList<>(blocks.entrySet());
        java.util.Collections.reverse(entries);
        for (var e : entries) level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_ALL);
        dayTime = null;
        weather = null;
        blocks.clear();
    }

    /** What this scene has changed up to a moment, and how it looks then (D189). */
    record Kept(
            Long dayTime,
            int[] weather,
            Map<BlockPos, BlockState> before,
            long timeNow,
            int[] weatherNow,
            Map<BlockPos, BlockState> now) {}

    Kept keep() {
        Map<BlockPos, BlockState> now = new LinkedHashMap<>();
        blocks.keySet().forEach(at -> now.put(at, level.getBlockState(at)));
        return new Kept(dayTime, weather, new LinkedHashMap<>(blocks), level.getDayTime(), snapshotWeather(), now);
    }

    void back(Kept to) {
        if (dayTime != null) level.setDayTime(to.timeNow);
        if (weather != null) weather(to.weatherNow);
        dayTime = to.dayTime;
        weather = to.weather;
        var entries = new java.util.ArrayList<>(blocks.entrySet());
        java.util.Collections.reverse(entries);
        for (var e : entries)
            level.setBlock(e.getKey(), to.now.getOrDefault(e.getKey(), e.getValue()), Block.UPDATE_ALL);
        blocks.clear();
        blocks.putAll(to.before);
    }

    private void weather(int[] w) {
        level.setWeatherParameters(w[0], w[1], w[2] == 1, w[3] == 1);
    }

    boolean touched() {
        return dayTime != null || weather != null || !blocks.isEmpty();
    }
}
