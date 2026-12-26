package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import net.minecraft.resources.ResourceLocation;

/** "minecraft:zombie" or "#minecraft:undead"; validated against registries in-game, not at parse. */
public record IdOrTag(ResourceLocation id, boolean tag) {
    public static final Codec<IdOrTag> CODEC = Codec.STRING.comapFlatMap(
            s -> s.startsWith("#")
                    ? Primitives.ID
                            .parse(
                                    com.mojang.serialization.JsonOps.INSTANCE,
                                    new com.google.gson.JsonPrimitive(s.substring(1)))
                            .map(id -> new IdOrTag(id, true))
                    : Primitives.ID
                            .parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(s))
                            .map(id -> new IdOrTag(id, false)),
            v -> (v.tag ? "#" : "") + v.id);

    /** Of something the author has written; what is no id is nothing in the game. */
    public static IdOrTag of(String s) {
        boolean tag = s.startsWith("#");
        ResourceLocation id = ResourceLocation.tryParse(tag ? s.substring(1) : s);
        return new IdOrTag(id == null ? ResourceLocation.fromNamespaceAndPath("mce", "nothing") : id, tag);
    }
}
