package dev.mce.runtime.stage;

import dev.mce.runtime.mixin.ServerParts;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The worlds locations are in (D214). They are made while the game runs, only when a location needs them, and are not
 * written into the settings of the save: a world without locations has none of it, and no warning is shown for it.
 */
public final class StageLevels {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Stage");
    /** Locations whose files go away before the world is open the next time. */
    private static final String GONE = "mce_stages_gone.txt";

    private StageLevels() {}

    public static void listen(IEventBus bus) {
        bus.addListener(ServerAboutToStartEvent.class, e -> sweep(e.getServer()));
        bus.addListener(ServerStartingEvent.class, e -> Stages.get(e.getServer()).open(e.getServer()));
        bus.addListener(FinalizeSpawnEvent.class, e -> {
            boolean itself = e.getSpawnType() == MobSpawnType.NATURAL || e.getSpawnType() == MobSpawnType.CHUNK_GENERATION;
            if (itself && Ground.stage(e.getEntity().level().dimension())) e.setSpawnCancelled(true);
        });
    }

    private static LevelStorageSource.LevelStorageAccess storage(MinecraftServer server) {
        return ((ServerParts) server).mce$storage();
    }

    static ServerLevel of(MinecraftServer server, ResourceKey<Level> key) {
        ServerLevel there = server.getLevel(key);
        if (there != null) return there;
        ServerLevel over = server.overworld();
        var world = server.getWorldData();
        ServerLevel made = new ServerLevel(
                server,
                ((ServerParts) server).mce$executor(),
                storage(server),
                new StageTime(world, world.overworldData()),
                key,
                new LevelStem(over.dimensionTypeRegistration(), land(server.registryAccess(), key)),
                new Quiet(),
                false,
                BiomeManager.obfuscateSeed(world.worldGenOptions().seed()),
                List.of(),
                false,
                over.getRandomSequences());
        over.getWorldBorder().addListener(new BorderChangeListener.DelegateBorderChangeListener(made.getWorldBorder()));
        server.forgeGetWorldMap().put(key, made);
        server.markWorldsDirty();
        NeoForge.EVENT_BUS.post(new LevelEvent.Load(made));
        return made;
    }

    private static ChunkGenerator land(RegistryAccess all, ResourceKey<Level> key) {
        HolderGetter<Biome> biomes = all.lookupOrThrow(Registries.BIOME);
        if (key.equals(Ground.PLAIN.level))
            return new NoiseBasedChunkGenerator(
                    MultiNoiseBiomeSource.createFromPreset(all.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                            .getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)),
                    all.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        List<FlatLayerInfo> layers = key.equals(Ground.FLAT.level)
                ? List.of(
                        layer(1, Blocks.BEDROCK), layer(Stages.FLOOR + 60, Blocks.STONE), layer(3, Blocks.DIRT), layer(1, Blocks.GRASS_BLOCK))
                : List.of(layer(1, Blocks.AIR));
        var plains = biomes.getOrThrow(Biomes.PLAINS);
        return new FlatLevelSource(new FlatLevelGeneratorSettings(
                        Optional.of(net.minecraft.core.HolderSet.empty()), plains, List.of())
                .withBiomeAndLayers(layers, Optional.of(net.minecraft.core.HolderSet.empty()), plains));
    }

    private static FlatLayerInfo layer(int high, Block of) {
        return new FlatLayerInfo(high, of);
    }

    // --- what is deleted ---

    /** The files of a location cannot be deleted while its world is open. */
    static void gone(MinecraftServer server, Ground ground, int n) {
        Path list = storage(server).getDimensionPath(Level.OVERWORLD).resolve(GONE);
        try {
            Files.writeString(
                    list,
                    ground.name() + " " + n + "\n",
                    java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOGGER.warn("The files of a location stay: {}", e.toString());
        }
    }

    private static void sweep(MinecraftServer server) {
        Path list = storage(server).getDimensionPath(Level.OVERWORLD).resolve(GONE);
        if (!Files.exists(list)) return;
        try {
            for (String line : Files.readAllLines(list)) {
                String[] w = line.split(" ");
                Ground ground = Ground.valueOf(w[0]);
                Path all = storage(server).getDimensionPath(ground.level);
                int from = Stages.middle(Integer.parseInt(w[1])) - Stages.APART / 2 >> 9, z = Stages.line(ground) - Stages.APART / 2 >> 9;
                for (String kind : new String[] {"region", "entities", "poi"})
                    for (int i = 0; i < 16; i++)
                        Files.deleteIfExists(all.resolve(kind).resolve("r." + (from + i % 4) + "." + (z + i / 4) + ".mca"));
            }
            Files.delete(list);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("The files of a location stay: {}", e.toString());
        }
    }

    /** The bar of a world that is loading has nothing to show here. */
    private static final class Quiet implements ChunkProgressListener {
        @Override
        public void updateSpawnPos(ChunkPos center) {}

        @Override
        public void onStatusChange(ChunkPos chunk, ChunkStatus status) {}

        @Override
        public void start() {}

        @Override
        public void stop() {}
    }
}
