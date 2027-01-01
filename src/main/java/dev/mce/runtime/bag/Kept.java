package dev.mce.runtime.bag;

import dev.mce.data.model.WorldRules;
import dev.mce.data.model.WorldRules.Keeps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

/** What a player who died gets back (D254). It is put aside before the game lets all fall, and saved with the player. */
public final class Kept {
    private static final String NAME = "mce_kept";
    private static final int BACK = -2, BELT = -3;

    private Kept() {}

    /** They have died just now and everything is still on them. */
    public static void aside(ServerPlayer p, WorldRules rules) {
        if (p.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        Keeps how = rules.keeps().orElse(Keeps.DROP);
        boolean xp = rules.xp().orElse(how == Keeps.ALL);
        if (how == Keeps.DROP && !xp) return;
        ListTag items = new ListTag();
        Inventory of = p.getInventory();
        Carried c = Carried.of(p);
        if (how != Keeps.DROP) {
            boolean lost = how == Keeps.LOSE;
            for (int i = 0; i < of.getContainerSize(); i++)
                if (how != Keeps.WORN || Inventory.isHotbarSlot(i) || i >= Inventory.INVENTORY_SIZE)
                    put(p, items, i, of.removeItemNoUpdate(i), lost);
            put(p, items, BACK, c.back(), lost);
            put(p, items, BELT, c.belt(), lost);
            c.back(ItemStack.EMPTY);
            c.belt(ItemStack.EMPTY);
        }
        CompoundTag t = new CompoundTag();
        t.put("items", items);
        t.putBoolean("xp", xp);
        t.putBoolean("gone", how == Keeps.LOSE);
        if (xp) {
            t.putInt("level", p.experienceLevel);
            t.putInt("total", p.totalExperience);
            t.putFloat("progress", p.experienceProgress);
        }
        CompoundTag own = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG); // this part outlives a death
        own.put(NAME, t);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, own);
    }

    private static void put(ServerPlayer p, ListTag out, int slot, ItemStack s, boolean lost) {
        if (s.isEmpty() || lost) return;
        CompoundTag t = new CompoundTag();
        t.putInt("at", slot);
        t.put("is", s.save(p.registryAccess()));
        out.add(t);
    }

    /** No orbs for what stays with them, and none where everything is lost. */
    public static boolean orbs(Player p) {
        return !p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(NAME)
                || !tag(p).getBoolean("xp") && !tag(p).getBoolean("gone");
    }

    private static CompoundTag tag(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(NAME);
    }

    /** They live again. */
    public static void back(ServerPlayer p) {
        CompoundTag own = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!own.contains(NAME) || p.isDeadOrDying()) return;
        CompoundTag t = own.getCompound(NAME);
        own.remove(NAME);
        Inventory to = p.getInventory();
        Carried c = Carried.of(p);
        for (Tag e : t.getList("items", Tag.TAG_COMPOUND)) {
            CompoundTag o = (CompoundTag) e;
            ItemStack s = ItemStack.parseOptional(p.registryAccess(), o.getCompound("is"));
            int at = o.getInt("at");
            if (at == BACK && c.back().isEmpty()) c.back(s);
            else if (at == BELT && c.belt().isEmpty()) c.belt(s);
            else if (at >= 0 && at < to.getContainerSize() && to.getItem(at).isEmpty()) to.setItem(at, s);
            else to.placeItemBackInInventory(s);
        }
        p.setData(Bags.CARRIED, c);
        if (!t.getBoolean("xp")) return;
        p.totalExperience = t.getInt("total");
        p.experienceProgress = t.getFloat("progress");
        p.setExperienceLevels(t.getInt("level"));
    }
}
