package dev.mce.runtime.bag;

import dev.mce.runtime.play.Fragments;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Everything a player has, in the slots, in the backpack and in the purse: one stack for each kind, with how many there are. */
public final class Belongings {
    private Belongings() {}

    /** The thing in the hand comes first; both sides count in the same order. */
    public static List<ItemStack> of(Player p) {
        List<ItemStack> out = new ArrayList<>();
        Inventory inv = p.getInventory();
        add(out, inv.getSelected());
        int held = inv.selected;
        for (int i = 0; i < inv.getContainerSize(); i++) if (i != held) add(out, inv.getItem(i));
        for (ItemStack s : BagRules.inBack(p)) add(out, s);
        if (Fragments.in(p) > 0) add(out, new ItemStack(Fragments.item(), Fragments.in(p)));
        return out;
    }

    private static void add(List<ItemStack> to, ItemStack s) {
        if (s.isEmpty()) return;
        for (ItemStack t : to)
            if (ItemStack.isSameItemSameComponents(t, s)) {
                t.grow(s.getCount());
                return;
            }
        to.add(s.copy());
    }

    /** Takes away {@code count} of them, first those in the purse and in the slots. */
    public static void take(ServerPlayer p, ItemStack like, int count) {
        Inventory inv = p.getInventory();
        int left = count - (Fragments.is(like) ? Fragments.take(p, count) : 0);
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++)
            if (ItemStack.isSameItemSameComponents(inv.getItem(i), like))
                left -= inv.removeItem(i, left).getCount();
        inv.setChanged();
        if (left <= 0) return;
        Carried c = Carried.of(p);
        Shelf in = c.inside();
        if (in == null) return;
        for (Shelf.Thing t : in.all) {
            if (left <= 0 || !ItemStack.isSameItemSameComponents(t.stack, like)) continue;
            int n = Math.min(left, t.stack.getCount());
            t.stack.shrink(n);
            left -= n;
        }
        c.store(in);
        p.syncData(Bags.CARRIED);
    }
}
