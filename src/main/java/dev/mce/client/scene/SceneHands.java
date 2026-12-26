package dev.mce.client.scene;

import dev.mce.runtime.timeline.SceneTimeline;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** What the scene puts into the hands of those in it (D23). */
final class SceneHands {
    private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private SceneHands() {}

    private static ItemStack held(SceneTimeline line, String id, EquipmentSlot slot, int now) {
        return line.held(id, slot == EquipmentSlot.OFFHAND, now)
                .map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i)))
                .orElse(ItemStack.EMPTY);
    }

    /** The stand-in of the viewer keeps what they really hold when the scene gives nothing. */
    static void hold(SceneTimeline line, StandIn who, int now) {
        for (EquipmentSlot slot : HANDS) {
            ItemStack own = held(line, SceneTimeline.PLAYER, slot, now);
            if (own.isEmpty()) who.props.remove(slot);
            else if (!who.props.containsKey(slot) || !who.props.get(slot).is(own.getItem())) who.props.put(slot, own);
        }
    }

    static void hold(SceneTimeline line, LivingEntity who, String id, int now) {
        for (EquipmentSlot slot : HANDS) {
            ItemStack own = held(line, id, slot, now);
            if (!ItemStack.matches(who.getItemBySlot(slot), own)) who.setItemSlot(slot, own);
        }
    }
}
