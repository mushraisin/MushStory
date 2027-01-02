package dev.mce.runtime.story;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Action;
import dev.mce.data.model.Camp;
import dev.mce.data.model.FolkDef;
import dev.mce.data.model.IdOrTag;
import dev.mce.runtime.folk.Folks;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.BondRun;
import dev.mce.runtime.play.Corner;
import dev.mce.runtime.play.GrowRun;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What is sold in the story and how much of it a player has bought (D67). Part of {@link StoryProgress}. */
public final class StoryShops {
    /** @param goods what lay there for this player when they came, in the order they see it */
    private record Open(int token, Action.Shop shop, String where, String who, List<Action.Ware> goods) {}

    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Shops");
    private static final double NEAR = 5;

    private final Map<UUID, Open> open = new HashMap<>();
    /** Only of what is limited: player, then shop and ware, how many times. */
    private final Map<UUID, Map<String, Integer>> bought = new HashMap<>();

    private int nextToken = 1;
    private final VillagerTrades villagers = new VillagerTrades(() -> nextToken++);

    public VillagerTrades villagers() {
        return villagers;
    }

    private boolean dirty;

    void open(ServerPlayer p, Action.Shop shop, String where) {
        Open o = new Open(nextToken++, shop, where, who(p, shop), goods(p, shop));
        if (o.goods.isEmpty()) {
            LOGGER.warn("Nothing of the shop {} is for {} now, it stays closed", where, p.getScoreboardName());
            return;
        }
        open.put(p.getUUID(), o);
        Corner.when(p, shop.anchor(), () -> {
            if (open.get(p.getUUID()) == o && !p.hasDisconnected()) send(p, o, Corner.shop(p, shop.anchor()));
        });
    }

    private static List<Action.Ware> goods(ServerPlayer p, Action.Shop shop) {
        var facts = MceServices.get().npcs().context(p);
        return shop.goods().stream()
                .filter(w -> w.require().isEmpty() || Evaluator.test(w.require().get(), facts))
                .toList();
    }

    /** Named by the author, or the one who talks, or somebody right there. */
    private static String who(ServerPlayer p, Action.Shop shop) {
        if (shop.npc().isPresent()) return shop.npc().get().toString();
        String talks = MceServices.get().dialogues().talker(p.getUUID());
        if (talks.contains(":")) return talks;
        return p.level().getEntitiesOfClass(NpcEntity.class, p.getBoundingBox().inflate(NEAR)).stream()
                .filter(n -> n.npcId().isPresent())
                .min(Comparator.comparingDouble(p::distanceToSqr))
                .map(n -> n.npcId().get().toString())
                .orElse("");
    }

    /** The shop the player has open, 0 without one. */
    public int token(UUID who) {
        return open.containsKey(who) ? open.get(who).token : 0;
    }

    public void onBuy(ServerPlayer p, ShopPayloads.Buy b) {
        if (villagers.takes(p, b)) return;
        Open o = open.get(p.getUUID());
        if (o == null || o.token != b.token() || b.index() < 0) return;
        if (b.index() >= o.goods.size() || p.isDeadOrDying()) return;
        Action.Ware w = o.goods.get(b.index());
        IdOrTag pay = new IdOrTag(w.pay(), false);
        if (left(p.getUUID(), o, w) == 0 || Inventories.count(p, pay) < price(p, o, w)) return;
        if (BuiltInRegistries.ITEM.getOptional(w.item()).isEmpty()) return;
        if (w.price() > 0) Inventories.take(p, pay, price(p, o, w));
        Inventories.give(p, w.item(), w.count(), false);
        if (w.limit().isPresent()) {
            bought.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).merge(key(o, w), 1, Integer::sum);
            dirty = true;
        }
        send(p, o, "");
        Actions.run(p, w.actions(), o.where);
    }

    /** Those who know how to trade and friends pay less, but never nothing (D129, D176). */
    private static int price(ServerPlayer p, Open o, Action.Ware w) {
        if (w.price() == 0) return 0;
        double friend = o.shop.friends() == 0 || o.who.isEmpty()
                ? 0
                : o.shop.friends() / 100.0 * BondRun.of(p.getUUID(), ResourceLocation.parse(o.who)) / Camp.CLOSE;
        return (int) Math.max(1, Math.round(w.price() * (1 - friend) * why(p, o).prices() / 100.0 / (1 + GrowRun.more(p, "trade"))));
    }

    /** What those the trader belongs to think of the player (D281). */
    private static ShopPayloads.Why why(ServerPlayer p, Open o) {
        ResourceLocation npc = ResourceLocation.tryParse(o.who);
        if (o.who.isEmpty() || npc == null) return ShopPayloads.Why.NOTHING;
        Folks folks = MceServices.get().progress().folks();
        return folks.prices(p, npc)
                .map(id -> new ShopPayloads.Why(
                        Folks.def(id).filter(FolkDef::shown).map(FolkDef::name).orElse(""), folks.step(p, id).name(), folks.step(p, id).prices()))
                .orElse(ShopPayloads.Why.NOTHING);
    }

    /** The same thing stays the same when others are added before it. */
    private static String key(Open o, Action.Ware w) {
        return StoryWorld.story(o.where) + "|" + o.shop.text() + "|" + w.item() + "|" + w.count() + "|" + w.pay();
    }

    /** How many times more, -1 without a limit. */
    private int left(UUID who, Open o, Action.Ware w) {
        if (w.limit().isEmpty()) return -1;
        return Math.max(0, w.limit().get() - bought.getOrDefault(who, Map.of()).getOrDefault(key(o, w), 0));
    }

    private void send(ServerPlayer p, Open o, String corner) {
        List<ShopPayloads.Ware> all = new ArrayList<>();
        for (Action.Ware w : o.goods)
            all.add(new ShopPayloads.Ware(
                    stack(w.item()), w.count(), stack(w.pay()), price(p, o, w), left(p.getUUID(), o, w), ItemStack.EMPTY));
        MceNetwork.send(p, new ShopPayloads.Shop(o.token, o.shop.text(), o.shop.look(), corner, new ShopPayloads.Trader(o.who, why(p, o)), all));
    }

    private static ItemStack stack(ResourceLocation id) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElse(Items.BARRIER));
    }

    void forget(UUID who, String story) {
        open.remove(who);
        dirty |= bought.getOrDefault(who, new HashMap<>()).keySet().removeIf(k -> k.startsWith(story + "|"));
    }

    void clear() {
        villagers.clear();
        open.clear();
        bought.clear();
        dirty = false;
    }

    boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    JsonObject save() {
        JsonObject out = new JsonObject();
        bought.forEach((who, all) -> {
            JsonObject o = new JsonObject();
            all.forEach(o::addProperty);
            out.add(who.toString(), o);
        });
        return out;
    }

    void load(JsonObject from) {
        from.entrySet().forEach(e -> {
            Map<String, Integer> all = new HashMap<>();
            e.getValue()
                    .getAsJsonObject()
                    .entrySet()
                    .forEach(x -> all.put(x.getKey(), x.getValue().getAsInt()));
            try {
                bought.put(UUID.fromString(e.getKey()), all);
            } catch (IllegalArgumentException ignored) {
                // a broken player key costs only that player's list
            }
        });
    }
}
