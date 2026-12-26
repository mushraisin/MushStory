package dev.mce.runtime.bag;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** What the game asks when a thing finds no room in the slots. */
public final class Stowing {
    private Stowing() {}

    public static boolean stow(Player p, ItemStack s) {
        if (!(p instanceof ServerPlayer sp) || !Carried.of(p).stow(s)) return false;
        sp.syncData(Bags.CARRIED);
        return true;
    }
}
