package dev.mce.runtime.bag;

import dev.mce.data.model.Bag;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;

/** What hangs in the loops of a belt (D154). Things of other mods are known by what they do or by a tag. */
public final class Loops {
    private static final TagKey<Item> LIGHTS = tag("hangs/light"), WEAPONS = tag("hangs/weapon");

    private Loops() {}

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    static boolean takes(Bag.Loop k, ItemStack s) {
        return switch (k) {
            case PLAIN, HIDDEN -> true;
            case LIGHT -> s.is(LIGHTS) || shines(s) > 0;
            case QUICK -> weapon(s);
        };
    }

    /** How light a block is when it stands, 0 to 15. */
    public static int shines(ItemStack s) {
        return s.getItem() instanceof BlockItem b
                ? b.getBlock().defaultBlockState().getLightEmission()
                : 0;
    }

    private static boolean weapon(ItemStack s) {
        if (s.is(WEAPONS) || s.getItem() instanceof ProjectileWeaponItem || s.getItem() instanceof TridentItem)
            return true;
        double[] hits = {0};
        s.forEachModifier(EquipmentSlot.MAINHAND, (what, m) -> {
            if (what.is(Attributes.ATTACK_DAMAGE)) hits[0] += m.amount();
        });
        return hits[0] >= 3;
    }
}
