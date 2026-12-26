package dev.mce.runtime.stage;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/** What a location begins with (D214). */
public enum Ground {
    /** Nothing but a small floor to stand on. */
    EMPTY("stage"),
    /** Grass without an end. */
    FLAT("stage_flat"),
    /** What is around the author now, block by block. */
    COPY("stage"),
    PLAIN("stage_land"),
    FOREST("stage_land"),
    DESERT("stage_land"),
    SNOW("stage_land"),
    MOUNTAIN("stage_land"),
    SHORE("stage_land");

    public final ResourceKey<Level> level;

    Ground(String level) {
        this.level = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("mce", level));
    }

    /** Land the game makes itself; the others are made here. */
    boolean land() {
        return level.location().getPath().equals("stage_land");
    }

    boolean is(Holder<Biome> b) {
        return switch (this) {
            case PLAIN -> b.is(Biomes.PLAINS) || b.is(Biomes.SUNFLOWER_PLAINS);
            case FOREST -> tag(b, BiomeTags.IS_FOREST);
            case DESERT -> b.is(Biomes.DESERT);
            case SNOW -> b.is(Biomes.SNOWY_PLAINS) || b.is(Biomes.SNOWY_TAIGA);
            case MOUNTAIN -> b.is(Biomes.MEADOW) || b.is(Biomes.WINDSWEPT_HILLS) || tag(b, BiomeTags.IS_MOUNTAIN);
            case SHORE -> b.is(Biomes.BEACH);
            default -> true;
        };
    }

    private static boolean tag(Holder<Biome> b, TagKey<Biome> t) {
        return b.is(t);
    }

    static boolean stage(ResourceKey<Level> level) {
        ResourceLocation id = level.location();
        return id.getNamespace().equals("mce") && id.getPath().startsWith("stage");
    }
}
