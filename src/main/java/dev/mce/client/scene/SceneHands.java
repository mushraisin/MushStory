package dev.mce.client.scene;

import dev.mce.client.NpcLookEvent;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.Worn;
import dev.mce.runtime.timeline.SceneTimeline;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** What the scene puts into the hands of those in it (D23). */
final class SceneHands {
    private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private SceneHands() {}

    private static ItemStack held(SceneTimeline line, String id, EquipmentSlot slot, int now) {
        return line.held(id, slot == EquipmentSlot.OFFHAND, now)
                .map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i)))
                .orElse(ItemStack.EMPTY);
    }

    /** @param real the stand-in keeps what the player really holds when the scene gives nothing; else its hands are empty */
    static void hold(SceneTimeline line, StandIn who, int now, boolean real) {
        for (EquipmentSlot slot : HANDS) {
            ItemStack own = held(line, SceneTimeline.PLAYER, slot, now);
            if (real && line.held(SceneTimeline.PLAYER, slot == EquipmentSlot.OFFHAND, now).isEmpty()) who.props.remove(slot);
            else if (!who.props.containsKey(slot) || !who.props.get(slot).is(own.getItem())) who.props.put(slot, own);
        }
    }

    /** While the scene says nothing about a hand, there is what the character always holds. */
    static void hold(SceneTimeline line, NpcEntity who, String id, int now) {
        var look = who.npcId()
                .map(i -> NeoForge.EVENT_BUS.post(new NpcLookEvent(i.toString())).look())
                .orElse(null);
        for (EquipmentSlot slot : HANDS) {
            boolean off = slot == EquipmentSlot.OFFHAND;
            ItemStack own = held(line, id, slot, now);
            if (look != null && line.held(id, off, now).isEmpty())
                own = (off ? look.held().offhand() : look.held().hand())
                        .map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i)))
                        .orElse(ItemStack.EMPTY);
            if (!ItemStack.matches(who.getItemBySlot(slot), own)) who.setItemSlot(slot, own);
        }
        if (look == null || who.level().getEntity(who.getId()) == who) return; // what one in the world has on, it knows itself
        Worn.of(look.held().wears()).forEach((slot, s) -> {
            if (!ItemStack.matches(who.getItemBySlot(slot), s)) who.setItemSlot(slot, s);
        });
    }
}
