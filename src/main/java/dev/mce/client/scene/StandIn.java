package dev.mce.client.scene;

import dev.mce.client.anim.Mannequin;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** The viewer as a scene shows them (D23), standing and moving where the scene says. */
final class StandIn extends Mannequin {
    /** The camera looks through its eyes, so the head is not drawn. */
    boolean firstPerson;

    StandIn(LocalPlayer real) {
        super(real);
    }

    @Override
    protected boolean blinks() {
        return true;
    }

    /** Things the scene put into its hands instead of the real ones. */
    final Map<EquipmentSlot, ItemStack> props = new EnumMap<>(EquipmentSlot.class);

    @Override
    protected ItemStack wears(EquipmentSlot slot) {
        if (props != null && props.containsKey(slot)) return props.get(slot); // asked by the constructor too
        return slot == EquipmentSlot.HEAD && firstPerson ? ItemStack.EMPTY : super.wears(slot);
    }
}
