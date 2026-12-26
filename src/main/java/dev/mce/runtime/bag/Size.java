package dev.mce.runtime.bag;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.model.Bag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * How many cells a thing takes. The first of these that knows it: the author, the data map {@code mce:size} (which any
 * mod or pack may add to), the kind of item, how hard it hits.
 */
public record Size(int width, int height) {
    public static final Size ONE = new Size(1, 1);
    private static final Codec<Size> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.intRange(1, 4).fieldOf("width").forGetter(Size::width),
                    Codec.intRange(1, 4).fieldOf("height").forGetter(Size::height))
            .apply(i, Size::new));
    static final DataMapType<net.minecraft.world.item.Item, Size> MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath("mce", "size"), Registries.ITEM, CODEC)
            .synced(CODEC, false)
            .build();

    public Size turned() {
        return new Size(height, width);
    }

    public int area() {
        return width * height;
    }

    public static Size of(ItemStack s, Bag rules) {
        if (s.isEmpty()) return ONE;
        for (Bag.Sized z : rules.sizes()) if (is(s, z.item())) return new Size(z.width(), z.height());
        Size known = s.getItemHolder().getData(MAP);
        return known != null ? known : kind(s);
    }

    private static boolean is(ItemStack s, String item) {
        ResourceLocation id = ResourceLocation.tryParse(item.startsWith("#") ? item.substring(1) : item);
        if (id == null) return false;
        return item.startsWith("#")
                ? s.is(TagKey.create(Registries.ITEM, id))
                : BuiltInRegistries.ITEM.getKey(s.getItem()).equals(id);
    }

    /** For things of other mods that nobody has told us about. */
    private static Size kind(ItemStack s) {
        var i = s.getItem();
        if (i instanceof SwordItem || i instanceof ShovelItem) return new Size(1, 2);
        if (i instanceof DiggerItem || i instanceof CrossbowItem) return new Size(2, 2);
        if (i instanceof BowItem || i instanceof ShieldItem) return new Size(2, 3);
        if (i instanceof TridentItem) return new Size(1, 3);
        if (i instanceof ArmorItem a)
            return a.getEquipmentSlot() == EquipmentSlot.CHEST || a.getEquipmentSlot() == EquipmentSlot.LEGS
                    ? new Size(2, 3)
                    : new Size(2, 2);
        double[] hits = {0};
        s.forEachModifier(EquipmentSlot.MAINHAND, (what, m) -> {
            if (what.is(Attributes.ATTACK_DAMAGE)) hits[0] += m.amount();
        });
        return hits[0] >= 9 ? new Size(1, 3) : hits[0] >= 3 ? new Size(1, 2) : ONE;
    }
}
