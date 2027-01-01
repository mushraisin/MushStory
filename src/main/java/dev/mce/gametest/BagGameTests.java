package dev.mce.gametest;

import com.google.gson.JsonObject;
import dev.mce.MceMod;
import dev.mce.data.model.Bag;
import dev.mce.runtime.bag.BagMoves;
import dev.mce.runtime.bag.BagRules;
import dev.mce.runtime.bag.Bags;
import dev.mce.runtime.bag.Carried;
import dev.mce.runtime.bag.Shelf;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D102: whatever a player does with the bag, nothing is lost and nothing comes twice. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BagGameTests {
    private static final Item[] THINGS = {
        Items.IRON_SWORD,
        Items.BOW,
        Items.BREAD,
        Items.IRON_CHESTPLATE,
        Items.SHIELD,
        Items.STICKY_PISTON,
        Items.TRIDENT,
        Items.ENDER_PEARL,
        Items.OAK_BOAT,
        Items.LEATHER_BOOTS,
        Items.APPLE
    };

    private BagGameTests() {}

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper helper, Bag rules) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        BagRules.begin(p, rules);
        return p;
    }

    private static Item own(String name) {
        return BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, name));
    }

    private static void add(Map<String, Integer> to, ItemStack s) {
        if (!s.isEmpty()) to.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
        BagRules.within(s).forEach(i -> add(to, i));
    }

    private static Map<String, Integer> all(GameTestHelper helper, ServerPlayer p) {
        Map<String, Integer> out = new TreeMap<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            add(out, p.getInventory().getItem(i));
        for (int i = 1; i <= 4; i++) add(out, p.inventoryMenu.getSlot(i).getItem());
        if (p.containerMenu != p.inventoryMenu)
            for (Slot s : p.containerMenu.slots) if (s.container != p.getInventory()) add(out, s.getItem());
        add(out, p.containerMenu.getCarried());
        add(out, Carried.of(p).back());
        add(out, Carried.of(p).belt());
        for (ItemEntity e : helper.getLevel()
                .getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(20)))
            if (e.getOwner() == p) add(out, e.getItem());
        return out;
    }

    private static ItemStack at(ServerPlayer p, String id) {
        int n = id.length() > 1 ? Integer.parseInt(id.substring(1)) : 0;
        Shelf in = Carried.of(p).inside();
        return switch (id.charAt(0)) {
            case 'w' -> Carried.of(p).back();
            case 'g' -> Carried.of(p).belt();
            case 'c' -> p.inventoryMenu.getSlot(1 + n).getItem();
            case 'm' -> p.containerMenu.getSlot(n).getItem();
            case 'b' -> in == null || n >= in.all.size() ? ItemStack.EMPTY : in.all.get(n).stack;
            default -> p.getInventory().getItem(n);
        };
    }

    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void nothingIsLostInTheBag(GameTestHelper helper) {
        for (int seed = 0; seed < 12; seed++) {
            Random r = new Random(seed);
            ServerPlayer p = player(
                    helper,
                    seed % 3 == 2
                            ? new Bag(true, 9, 3)
                            : new Bag(true, 5, 3));
            for (Item i : THINGS) p.getInventory().add(new ItemStack(i, 1 + r.nextInt(i.getDefaultMaxStackSize())));
            p.getInventory().add(new ItemStack(own("backpack")));
            p.getInventory().add(new ItemStack(own("satchel")));
            p.getInventory().add(new ItemStack(own("leather_belt")));
            p.getInventory().add(new ItemStack(Items.LANTERN, 2));
            if (seed % 2 == 1) {
                SimpleContainer chest = new SimpleContainer(27);
                p.openMenu(new SimpleMenuProvider(
                        (id, inv, who) -> ChestMenu.threeRows(id, inv, chest),
                        net.minecraft.network.chat.Component.empty()));
            }
            Map<String, Integer> before = all(helper, p);
            for (int step = 0; step < 400; step++) {
                List<String> from = new ArrayList<>(List.of("w", "g", "s36", "s37", "s38", "s39", "s40"));
                for (int i = 0; i < 36; i++) from.add((i < 9 ? "s" : "p") + i);
                for (int i = 0; i < 4; i++) from.add("c" + i);
                for (int i = 0; i < 12; i++) from.add("b" + i);
                if (seed % 2 == 1) for (int i = 0; i < 27; i++) from.add("m" + i);
                from.removeIf(i -> at(p, i).isEmpty());
                if (from.isEmpty()) break; // all was dropped
                String id = from.get(r.nextInt(from.size()));
                ItemStack s = at(p, id);
                JsonObject o = new JsonObject();
                int what = r.nextInt(20);
                o.addProperty(
                        "do",
                        what == 0
                                ? "sort"
                                : what < 4
                                        ? "quick"
                                        : what == 4 ? "touch" : what == 5 && step % 8 == 0 ? "drop" : "move");
                o.addProperty("from", what == 0 ? (r.nextBoolean() ? "p" : "b") : id);
                if (what == 4 && seed % 2 == 0) continue;
                o.addProperty("item", BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
                o.addProperty("count", r.nextInt(3) == 0 ? 1 + r.nextInt(s.getCount()) : s.getCount());
                String[] to = {
                    "p",
                    "b",
                    "s" + r.nextInt(9),
                    "s" + (36 + r.nextInt(5)),
                    r.nextBoolean() ? "w" : "g",
                    "c" + r.nextInt(4),
                    "m" + r.nextInt(27)
                };
                o.addProperty("to", what == 4 ? to[6] : to[r.nextInt(seed % 2 == 1 ? 7 : 6)]);
                o.addProperty("x", r.nextInt(9) - 1);
                o.addProperty("y", r.nextInt(4));
                o.addProperty("turned", r.nextBoolean());
                BagMoves.on(p, o);
                BagRules.tick(p);
                Map<String, Integer> now = all(helper, p);
                helper.assertTrue(
                        now.equals(before), "seed " + seed + " step " + step + ": " + o + " " + before + " -> " + now);
            }
            p.discard();
        }
        helper.succeed();
    }

    /** A slot more than the cells hold: it lies loose, is not lost, and is laid away as soon as there is room. */
    @GameTest(template = "lead")
    public static void whatDoesNotFitStays(GameTestHelper helper) {
        ServerPlayer p = player(helper, new Bag(true, 2, 2));
        for (int i = 9; i < 14; i++)
            p.getInventory().setItem(i, new ItemStack(Items.IRON_CHESTPLATE)); // as another mod does
        helper.assertTrue(
                Carried.of(p).pockets(p.getInventory()).loose.size() == 4 + 1, "all too large for two by two");
        for (int i = 9; i < 14; i++) p.getInventory().setItem(i, new ItemStack(THINGS[i - 9], 1));
        Shelf s = Carried.of(p).pockets(p.getInventory());
        helper.assertTrue(s.all.size() + s.loose.size() == 5, "five things");
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(
                !Carried.of(p).takes(p.getInventory(), 20, new ItemStack(Items.IRON_CHESTPLATE)),
                "there is no room for more");
        p.discard();
        helper.succeed();
    }

    /** Few slots at hand (D154): a belt opens some, each for its own things, and nothing is lost when it goes. */
    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void aBeltGivesSlots(GameTestHelper helper) {
        ServerPlayer p = player(helper, new Bag(true, 5, 3));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Carried c = Carried.of(p);
        var of = p.getInventory();
        helper.assertTrue(c.open(4) && !c.open(5), "two large ones and three");
        helper.assertTrue(!c.takes(of, 5, new ItemStack(Items.BREAD)), "there is no such slot");
        of.setItem(7, new ItemStack(Items.BREAD, 3)); // as a command does
        for (int i = 0; i < 6; i++) tick(p);
        helper.assertTrue(of.getItem(7).isEmpty() && of.countItem(Items.BREAD) == 3, "it has gone to where there is room");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(own("traveller_belt")));
        p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        helper.assertTrue(c.open(8), "the belt has four more");
        helper.assertTrue(
                c.loop(5) == Bag.Loop.QUICK && c.loop(6) == Bag.Loop.LIGHT && c.loop(7) == Bag.Loop.HIDDEN, "in order");
        helper.assertTrue(c.takes(of, 5, new ItemStack(Items.TRIDENT)), "a weapon of any size");
        helper.assertTrue(!c.takes(of, 5, new ItemStack(Items.BREAD)), "bread is no weapon");
        helper.assertTrue(c.takes(of, 6, new ItemStack(Items.SOUL_LANTERN)), "a light");
        helper.assertTrue(!c.takes(of, 6, new ItemStack(Items.IRON_SWORD)), "a sword gives no light");
        of.setItem(5, new ItemStack(Items.IRON_SWORD));
        of.setItem(6, new ItemStack(Items.LANTERN));
        of.setItem(7, new ItemStack(Items.DIAMOND, 2));
        for (int i = 0; i < 6; i++) tick(p);
        helper.assertTrue(of.getItem(5).is(Items.IRON_SWORD) && of.getItem(6).is(Items.LANTERN), "all stays there");
        helper.assertTrue(c.hung().size() == 2, "others see the sword and the lantern");
        var strap = new ItemStack(own("strap"), 9);
        of.setItem(0, strap);
        of.selected = 0;
        strap.use(p.level(), p, InteractionHand.MAIN_HAND);
        helper.assertTrue(of.getItem(0).getCount() == 9, "all nine are there: a strap has nothing to add");
        helper.succeed();
    }

    /** Another hero does not go on with the backpack and the belt of the one before. */
    @GameTest(template = "lead")
    public static void everyHeroHasTheirOwnBag(GameTestHelper helper) {
        ServerPlayer p = player(helper, new Bag(true, 5, 3));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        for (String s : List.of("rope_belt", "backpack")) {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(own(s)));
            p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        }
        helper.assertTrue(!Carried.of(p).belt().isEmpty() && !Carried.of(p).back().isEmpty(), "both are worn");
        String was = BagRules.keep(p);
        BagRules.wear(p, null);
        helper.assertTrue(Carried.of(p).belt().isEmpty() && Carried.of(p).back().isEmpty(), "the other one has none");
        helper.assertTrue(Carried.of(p).rules() != null, "the rules of the story stay");
        BagRules.wear(p, was);
        helper.assertTrue(Carried.of(p).belt().is(own("rope_belt")), "the belt is back");
        helper.assertTrue(Carried.of(p).back().is(own("backpack")) && Carried.of(p).open(5), "and the rest");
        helper.succeed();
    }

    private static void tick(ServerPlayer p) {
        p.tickCount++;
        BagRules.tick(p);
    }

    /** What is in the hidden pocket comes back with the player; the rest falls. */
    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void theHiddenPocketKeeps(GameTestHelper helper) {
        ServerPlayer p = player(helper, new Bag(true, 5, 3));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(own("traveller_belt")));
        p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        p.getInventory().setItem(7, new ItemStack(Items.DIAMOND, 2));
        p.getInventory().setItem(1, new ItemStack(Items.EMERALD));
        p.die(p.damageSources().generic());
        ServerPlayer next = player(helper, new Bag(true, 5, 3));
        net.neoforged.neoforge.event.EventHooks.onPlayerClone(next, p, true);
        Carried.of(next); // the rules come again with the story
        BagRules.begin(next, new Bag(true, 5, 3));
        for (int i = 0; i < 6; i++) tick(next);
        helper.assertTrue(next.getInventory().countItem(Items.DIAMOND) == 2, "the diamonds are back");
        helper.assertTrue(next.getInventory().countItem(Items.EMERALD) == 0, "the emerald fell");
        helper.assertTrue(Carried.of(next).belt().isEmpty(), "and so did the belt");
        helper.succeed();
    }

    /** The user: "all things added by the mod must be in the creative menu". */
    @GameTest(template = "lead")
    public static void allOwnThingsAreInTheCreativeMenu(GameTestHelper helper) {
        var level = helper.getLevel();
        List<Item> shown = new ArrayList<>();
        var with = new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess());
        for (CreativeModeTab t : BuiltInRegistries.CREATIVE_MODE_TAB) {
            if (t.getType() != CreativeModeTab.Type.CATEGORY) continue;
            t.buildContents(with);
            t.getDisplayItems().forEach(s -> shown.add(s.getItem()));
        }
        List<String> missing = new ArrayList<>();
        BuiltInRegistries.ITEM.forEach(i -> {
            var id = BuiltInRegistries.ITEM.getKey(i);
            if (id.getNamespace().equals(MceMod.MOD_ID) && !shown.contains(i)) missing.add(id.getPath());
        });
        helper.assertTrue(missing.isEmpty(), "not in a creative tab: " + missing);
        helper.assertTrue(Bags.CARRIED != null, "bags");
        helper.succeed();
    }
}
