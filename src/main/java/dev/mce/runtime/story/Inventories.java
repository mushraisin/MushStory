package dev.mce.runtime.story;

import dev.mce.data.model.IdOrTag;
import dev.mce.runtime.play.Fragments;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Item helpers shared by dialogues, quests and triggers. */
public final class Inventories {
    private Inventories() {}

    /** Gives (dropping what does not fit) or takes up to {@code count}; false if the item is unknown. */
    public static boolean give(ServerPlayer player, ResourceLocation itemId, int count, boolean take) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(itemId);
        if (item.isEmpty()) return false;
        if (take) take(player, new IdOrTag(itemId, false), count);
        else if (item.get() == Fragments.item()) Fragments.gain(player, count, List.of());
        else things(player, itemId, count);
        return true;
    }

    /** This very thing, with its name and all that is set in it. */
    public static void hand(ServerPlayer player, ItemStack s) {
        if (s.is(Fragments.item())) {
            Fragments.gain(player, s.getCount(), List.of());
            return;
        }
        ItemStack now = s.copy();
        if (!player.getInventory().add(now)) player.drop(now, false);
    }

    /** Into the pockets, whatever it is. */
    public static void things(ServerPlayer player, ResourceLocation itemId, int count) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(itemId);
        if (item.isEmpty()) return;
        Inventory inv = player.getInventory();
        int left = count;
        int max = new ItemStack(item.get()).getMaxStackSize();
        while (left > 0) {
            ItemStack stack = new ItemStack(item.get(), Math.min(left, max));
            left -= stack.getCount();
            if (!inv.add(stack)) player.drop(stack, false);
        }
    }

    /** How many matching items (id or #tag) the player carries. */
    public static int count(ServerPlayer player, IdOrTag what) {
        TagKey<Item> tag = what.tag() ? TagKey.create(Registries.ITEM, what.id()) : null;
        Item item = what.tag()
                ? null
                : BuiltInRegistries.ITEM.getOptional(what.id()).orElse(null);
        if (!what.tag() && item == null) return 0;
        Inventory inv = player.getInventory();
        int found = purse(tag, item) ? Fragments.in(player) : 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (tag != null ? s.is(tag) : s.is(item)) found += s.getCount();
        }
        return found;
    }

    /** Removes {@code count} matching items. */
    public static void take(ServerPlayer player, IdOrTag what, int count) {
        TagKey<Item> tag = what.tag() ? TagKey.create(Registries.ITEM, what.id()) : null;
        Item item = what.tag()
                ? null
                : BuiltInRegistries.ITEM.getOptional(what.id()).orElse(null);
        int left = purse(tag, item) ? count - Fragments.take(player, count) : count;
        if (left == 0) return; // to the game 0 means: only count them
        player.getInventory()
                .clearOrCountMatchingItems(
                        s -> tag != null ? s.is(tag) : item != null && s.is(item),
                        left,
                        player.inventoryMenu.getCraftSlots());
    }

    /** Fragments are not in the pockets but in the purse (D168). */
    private static boolean purse(TagKey<Item> tag, Item item) {
        return tag == null ? item == Fragments.item() : new ItemStack(Fragments.item()).is(tag);
    }
}
