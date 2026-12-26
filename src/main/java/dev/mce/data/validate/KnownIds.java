package dev.mce.data.validate;

import net.minecraft.resources.ResourceLocation;

/**
 * Game registry lookups for the validator. In-game this is backed by the built-in registries;
 * unit tests use {@link #ANY}. Sounds are not checked server-side: story sounds come from
 * resource packs (sounds.json) that the dedicated server never sees.
 */
public interface KnownIds {
    KnownIds ANY = new KnownIds() {
        @Override
        public boolean item(ResourceLocation id) {
            return true;
        }

        @Override
        public boolean entity(ResourceLocation id) {
            return true;
        }

        @Override
        public boolean particle(ResourceLocation id) {
            return true;
        }
    };

    /** Whether the game or a mod has anything of this name. */
    default boolean any(ResourceLocation id) {
        return item(id) || entity(id) || particle(id);
    }

    boolean item(ResourceLocation id);

    boolean entity(ResourceLocation id);

    boolean particle(ResourceLocation id);
}
