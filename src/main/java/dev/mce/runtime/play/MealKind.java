package dev.mce.runtime.play;

import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What a meal gives besides being full (D133). Food of other mods is known by the common tags in ours. */
public enum MealKind {
    SWEET("speed", 8, 3),
    MEAT("power", 10, 8),
    FISH("focus", 30, 8),
    GARDEN("mend", 30, 8),
    BREAD("hunger", 30, 8);

    public final String id = name().toLowerCase(java.util.Locale.ROOT);
    /** One of the gifts skills have too, so many percent, for so many minutes. */
    public final String gives;

    public final int much, minutes;
    private final TagKey<Item> tag;

    MealKind(String gives, int much, int minutes) {
        this.gives = gives;
        this.much = much;
        this.minutes = minutes;
        tag = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("mce", "meals/" + id));
    }

    public static Optional<MealKind> of(ItemStack s) {
        for (MealKind k : values()) if (s.is(k.tag)) return Optional.of(k);
        return Optional.empty();
    }
}
