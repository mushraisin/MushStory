package dev.mce.runtime.npc;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;

/** What somebody has on, by the items alone: each goes where it belongs, and a block goes on the head (D249). */
public final class Worn {
    public static final List<EquipmentSlot> PLACES =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private Worn() {}

    public static Map<EquipmentSlot, ItemStack> of(List<ResourceLocation> items) {
        Map<EquipmentSlot, ItemStack> out = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot s : PLACES) out.put(s, ItemStack.EMPTY);
        for (ResourceLocation id : items) {
            ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(id));
            Equipable e = Equipable.get(s);
            out.put(e != null && PLACES.contains(e.getEquipmentSlot()) ? e.getEquipmentSlot() : EquipmentSlot.HEAD, s);
        }
        return out;
    }
}
