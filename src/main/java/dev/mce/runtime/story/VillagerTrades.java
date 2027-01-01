package dev.mce.runtime.story;

import dev.mce.MceServices;
import dev.mce.data.model.Places.ShopLook;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.Rules;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.play.Always;
import dev.mce.runtime.play.Fragments;
import dev.mce.runtime.play.GrowRun;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * Villagers and wandering traders sell in the window of the mod, for fragments in place of emeralds (D205). What they
 * have, how often, what they learn and how they like somebody stays that of the game.
 */
public final class VillagerTrades {
    /** What stands for the villager where the id of a character is: this and the number of the body. */
    public static final String BODY = "@";

    private static final double FAR = 8;
    private static final int AT_ONCE = 64;

    private record Open(int token, AbstractVillager who, boolean fragments, ShopLook look) {}

    private final Map<UUID, Open> open = new HashMap<>();
    private final IntSupplier tokens;

    VillagerTrades(IntSupplier tokens) {
        this.tokens = tokens;
    }

    /** @return {@code false}: the window of the game opens */
    public static boolean opens(ServerPlayer p, AbstractVillager who) {
        Rules rules = MceServices.get().progress().plays(p.getUUID()).map(ProjectDef::rules).orElse(null);
        Rules.Trade how = Optional.ofNullable(rules).flatMap(Rules::trade).orElse(Rules.Trade.FRAGMENTS);
        if (!dev.mce.core.Ready.here()) return false;
        if (how == Rules.Trade.OFF || !Always.trades(p)) return false;
        ShopLook look = Optional.ofNullable(rules).flatMap(Rules::stall).orElseGet(() -> look(who));
        VillagerTrades all = MceServices.get().progress().shops().villagers();
        Open o = new Open(all.tokens.getAsInt(), who, how == Rules.Trade.FRAGMENTS && Fragments.kept(p), look);
        all.open.put(p.getUUID(), o);
        send(p, o);
        return true;
    }

    private static ShopLook look(AbstractVillager who) {
        if (!(who instanceof Villager v)) return ShopLook.WAGON;
        VillagerProfession is = v.getVillagerData().getProfession();
        return is == VillagerProfession.FISHERMAN
                ? ShopLook.HOLD
                : is == VillagerProfession.CLERIC || is == VillagerProfession.LIBRARIAN ? ShopLook.JARS : ShopLook.WAGON;
    }

    /** The window the player has open, 0 without one. */
    public int token(UUID who) {
        return open.containsKey(who) ? open.get(who).token : 0;
    }

    /** {@code true} when it was meant for a villager. */
    boolean takes(ServerPlayer p, ShopPayloads.Buy b) {
        Open o = open.get(p.getUUID());
        if (o == null || o.token != b.token()) return false;
        if (b.index() < 0) leave(p.getUUID());
        else if (goes(p, o) && b.index() < o.who.getOffers().size()) {
            MerchantOffer offer = o.who.getOffers().get(b.index());
            int n = 0;
            while (n < Math.min(b.many(), AT_ONCE) && deal(p, o, offer)) n++;
            if (n > 0) send(p, o);
        }
        return true;
    }

    /** Somebody who has gone away holds nobody up. */
    public void tick() {
        if (open.isEmpty()) return;
        for (UUID id : new ArrayList<>(open.keySet())) {
            Open o = open.get(id);
            if (o.who.getTradingPlayer() instanceof ServerPlayer p && p.getUUID().equals(id) && goes(p, o)) continue;
            if (o.who.getTradingPlayer() instanceof ServerPlayer p && p.getUUID().equals(id) && !p.hasDisconnected())
                MceNetwork.send(p, new ShopPayloads.Shop(o.token, "", o.look, "", "", List.of()));
            leave(id);
        }
    }

    private static boolean goes(ServerPlayer p, Open o) {
        return o.who.getTradingPlayer() == p
                && !p.hasDisconnected()
                && p.isAlive()
                && o.who.isAlive()
                && p.level() == o.who.level()
                && p.distanceTo(o.who) < FAR;
    }

    private void leave(UUID id) {
        Open o = open.remove(id);
        if (o != null && o.who.getTradingPlayer() != null && o.who.getTradingPlayer().getUUID().equals(id))
            o.who.setTradingPlayer(null);
    }

    void clear() {
        new ArrayList<>(open.keySet()).forEach(this::leave);
    }

    // --- prices ---

    private static boolean money(Open o, ItemStack s) {
        return o.fragments && s.is(Items.EMERALD);
    }

    private static ItemStack shown(Open o, ItemStack s) {
        return money(o, s) ? new ItemStack(Fragments.item(), s.getCount()) : s.copy();
    }

    /** Those who know how to trade pay less (D129). */
    private static int price(ServerPlayer p, MerchantOffer offer) {
        int n = offer.getCostA().getCount();
        return offer.getCostA().is(Items.EMERALD) ? (int) Math.max(1, Math.round(n / (1 + GrowRun.more(p, "trade")))) : n;
    }

    /** Emeralds from before are worth as much as fragments. */
    private static int has(ServerPlayer p, Open o, ItemCost cost) {
        int n = money(o, cost.itemStack()) ? Fragments.in(p) : 0;
        var all = p.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) if (fits(o, cost, all.getItem(i))) n += all.getItem(i).getCount();
        return n;
    }

    private static boolean fits(Open o, ItemCost cost, ItemStack s) {
        return cost.test(s) || money(o, cost.itemStack()) && Fragments.is(s);
    }

    private static void pay(ServerPlayer p, Open o, ItemCost cost, int many) {
        int rest = many - (money(o, cost.itemStack()) ? Fragments.take(p, many) : 0);
        var all = p.getInventory();
        for (int i = 0; i < all.getContainerSize() && rest > 0; i++) {
            if (!fits(o, cost, all.getItem(i))) continue;
            rest -= all.removeItem(i, rest).getCount();
        }
    }

    private static boolean deal(ServerPlayer p, Open o, MerchantOffer offer) {
        ItemCost a = offer.getItemCostA();
        Optional<ItemCost> b = offer.getItemCostB();
        int price = price(p, offer);
        if (offer.isOutOfStock() || has(p, o, a) < price) return false;
        if (b.isPresent() && has(p, o, b.get()) < b.get().count() + (b.get().item().equals(a.item()) ? price : 0)) return false;
        pay(p, o, a, price);
        b.ifPresent(c -> pay(p, o, c, c.count()));
        ItemStack out = offer.assemble();
        if (money(o, out)) Fragments.gain(p, out.getCount(), List.of(o.who.getEyePosition()));
        else if (!p.getInventory().add(out) || !out.isEmpty()) p.drop(out, false);
        o.who.notifyTrade(offer);
        p.awardStat(Stats.TRADED_WITH_VILLAGER);
        return true;
    }

    private static void send(ServerPlayer p, Open o) {
        List<ShopPayloads.Ware> all = new ArrayList<>();
        for (MerchantOffer x : o.who.getOffers()) {
            ItemStack result = shown(o, x.getResult());
            all.add(new ShopPayloads.Ware(
                    result,
                    result.getCount(),
                    shown(o, x.getItemCostA().itemStack()),
                    price(p, x),
                    x.isOutOfStock() ? 0 : x.getMaxUses() - x.getUses(),
                    shown(o, x.getCostB())));
        }
        MceNetwork.send(p, new ShopPayloads.Shop(o.token, "", o.look, "", BODY + o.who.getId(), all));
    }
}
