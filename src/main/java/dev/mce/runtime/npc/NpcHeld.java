package dev.mce.runtime.npc;

import dev.mce.data.model.Routine;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * What a character holds by its document (D220). It gets it once: what it has given away or put down does not come back
 * by itself, only when the author changes the document.
 */
final class NpcHeld {
    private final NpcEntity npc;
    private String hand = "", offhand = "";

    NpcHeld(NpcEntity npc) {
        this.npc = npc;
    }

    void wears(Routine.Held now) {
        hand = wears(EquipmentSlot.MAINHAND, hand, now.hand());
        offhand = wears(EquipmentSlot.OFFHAND, offhand, now.offhand());
    }

    private String wears(EquipmentSlot slot, String was, Optional<ResourceLocation> now) {
        String id = now.map(ResourceLocation::toString).orElse("");
        if (!id.equals(was)) npc.setItemSlot(slot, stack(now));
        return id;
    }

    static ItemStack stack(Optional<ResourceLocation> item) {
        return item.map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i))).orElse(ItemStack.EMPTY);
    }

    void save(CompoundTag tag) {
        tag.putString("mce_hand", hand);
        tag.putString("mce_offhand", offhand);
    }

    void load(CompoundTag tag) {
        hand = tag.getString("mce_hand");
        offhand = tag.getString("mce_offhand");
    }
}
