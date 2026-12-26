package dev.mce.client.play;

import dev.mce.data.model.Bag;
import dev.mce.runtime.bag.BagRules;
import dev.mce.runtime.bag.Carried;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;

/** The number keys with fewer slots at hand (D154); the wheel is in {@code InventoryMixin}. */
final class BeltKeys {
    private int last, before;
    private boolean again;

    /** The number of the weapon in the hand once more: it goes back, and what was in the hand before comes. */
    void before() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.player.hasInfiniteMaterials()) return;
        int held = mc.player.getInventory().selected;
        // the game would only choose it again, so the press can be taken from it
        if (held == last && Carried.of(mc.player).loop(held) == Bag.Loop.QUICK)
            while (mc.options.keyHotbarSlots[held].consumeClick()) again = true;
    }

    void tick(LocalPlayer p) {
        Carried c = Carried.of(p);
        var of = p.getInventory();
        if (c.rules() == null) return;
        if (again && of.selected == last && c.there(of, before)) of.selected = before;
        again = false;
        if (!c.there(of, of.selected) && !p.hasInfiniteMaterials()) of.selected = c.there(of, last) ? last : 0;
        if (of.selected != last) {
            before = last;
            last = of.selected;
            if (c.loop(last) == Bag.Loop.QUICK && !of.getSelected().isEmpty())
                p.playSound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.5f, 1.5f);
        }
        BagRules.draws(p, c);
    }
}
