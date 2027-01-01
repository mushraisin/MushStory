package dev.mce.runtime.npc;

import dev.mce.data.model.Routine;
import java.util.Arrays;
import java.util.List;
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
    private boolean took;
    private String worn = "";
    /** What a story has given it to put on, or null: then it is as in its document. */
    private List<ResourceLocation> put;

    NpcHeld(NpcEntity npc) {
        this.npc = npc;
    }

    void wears(Routine.Held now) {
        hand = wears(EquipmentSlot.MAINHAND, hand, now.hand());
        offhand = wears(EquipmentSlot.OFFHAND, offhand, now.offhand());
        dress(put != null ? put : now.wears());
    }

    private String wears(EquipmentSlot slot, String was, Optional<ResourceLocation> now) {
        String id = now.map(ResourceLocation::toString).orElse("");
        if (!id.equals(was)) npc.setItemSlot(slot, stack(now));
        return id;
    }

    void puts(List<ResourceLocation> items) {
        put = List.copyOf(items);
        dress(put);
    }

    private void dress(List<ResourceLocation> items) {
        String all = words(items);
        if (all.equals(worn)) return;
        worn = all;
        Worn.of(items).forEach(npc::setItemSlot);
    }

    private static String words(List<ResourceLocation> items) {
        return String.join(" ", items.stream().map(ResourceLocation::toString).toList());
    }

    /** What is in the hand was taken out of the world by a story. */
    void took() {
        took = true;
    }

    /** The story begins anew: the thing stands in its place again. */
    void returns() {
        if (put != null) {
            put = null;
            dress(npc.def().map(d -> d.held().wears()).orElse(List.of()));
        }
        if (!took) return;
        took = false;
        npc.setItemSlot(EquipmentSlot.MAINHAND, stack(npc.def().flatMap(d -> d.held().hand())));
    }

    static ItemStack stack(Optional<ResourceLocation> item) {
        return item.map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i))).orElse(ItemStack.EMPTY);
    }

    void save(CompoundTag tag) {
        tag.putString("mce_hand", hand);
        tag.putString("mce_offhand", offhand);
        if (took) tag.putBoolean("mce_took", true);
        tag.putString("mce_worn", worn);
        if (put != null) tag.putString("mce_put", words(put));
    }

    void load(CompoundTag tag) {
        hand = tag.getString("mce_hand");
        offhand = tag.getString("mce_offhand");
        took = tag.getBoolean("mce_took");
        worn = tag.getString("mce_worn");
        if (tag.contains("mce_put"))
            put = Arrays.stream(tag.getString("mce_put").split(" "))
                    .filter(s -> !s.isEmpty())
                    .map(ResourceLocation::parse)
                    .toList();
    }
}
