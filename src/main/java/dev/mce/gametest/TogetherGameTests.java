package dev.mce.gametest;

import com.google.gson.JsonParser;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.play.Fragments;
import dev.mce.runtime.variables.VariableStore;
import dev.mce.runtime.vote.Ballot;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Votes (D204) and the trade of villagers (D205). */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TogetherGameTests {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt", "vote");
    private static final String TALK = """
            { "schemaVersion": 1, "entry": "ask", "nodes": [
              { "id": "ask", "type": "choice", "vote": { "tie": "asked", "reach": 2 }, "options": [
                { "text": "mce.story.gt.a", "next": "end" },
                { "text": "mce.story.gt.b", "next": "after",
                  "consequences": [ { "type": "give", "item": "minecraft:apple" } ] } ] },
              { "id": "after", "type": "line", "text": "mce.story.gt.after", "next": "end" },
              { "id": "end", "type": "end" } ] }
            """;

    private TogetherGameTests() {}

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
        return p;
    }

    @GameTest(template = "lead")
    public static void theMajorityDecidesForAll(GameTestHelper helper) {
        RawFile file = new RawFile(
                ID,
                FileKind.DIALOGUE,
                RawFile.Origin.DATAPACK,
                "gametest",
                Optional.of(JsonParser.parseString(TALK)),
                Optional.empty());
        StoryRegistry registry = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(List.of(file), 1);
        DialogueService talks = new DialogueService(
                () -> registry, new VariableStore(() -> registry), new dev.mce.runtime.npc.Acquaintances());
        List<ServerPlayer> all = List.of(player(helper), player(helper), player(helper));
        var server = all.getFirst().server;
        try {
            talks.start(all.getFirst(), ID);
            var runner = talks.session(all.getFirst().getUUID()).orElseThrow();
            for (int i = 0; i < 3; i++) {
                int token = talks.asked(all.get(i).getUUID());
                helper.assertTrue(token != 0, "player " + i + " is not asked");
                talks.onChoose(all.get(i), new DialoguePayloads.Choose(token, i == 0 ? 0 : 1));
            }
            helper.assertTrue(runner.node().orElseThrow().id().equals("ask"), "one voice has decided");
            for (int i = 0; i < Ballot.SHOWN + 3; i++) talks.onServerTick(new ServerTickEvent.Post(() -> true, server));
            helper.assertTrue(runner.node().orElseThrow().id().equals("after"), "at " + runner.node());
            for (ServerPlayer p : all)
                helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "it has not happened to everybody");
        } finally {
            all.forEach(p -> server.getPlayerList().remove(p));
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void villagersSellForFragments(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Villager v = helper.spawnWithNoFreeWill(EntityType.VILLAGER, 3, 2, 2);
        v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.FARMER));
        MerchantOffers offers = new MerchantOffers();
        offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(Items.BREAD, 6), 2, 1, 0));
        offers.add(new MerchantOffer(new ItemCost(Items.WHEAT, 20), new ItemStack(Items.EMERALD), 9, 1, 0));
        v.setOffers(offers);
        var trades = MceServices.get().progress().shops().villagers();
        var shops = MceServices.get().progress().shops();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Fragments.kept(p), "no purse yet"))
                .thenExecute(() -> {
                    p.interactOn(v, InteractionHand.MAIN_HAND);
                    int token = trades.token(p.getUUID());
                    helper.assertTrue(token != 0 && v.isTrading(), "the window has not come");
                    shops.onBuy(p, new ShopPayloads.Buy(token, 0, 1));
                    helper.assertTrue(p.getInventory().countItem(Items.BREAD) == 0, "sold for nothing");
                    p.getInventory().add(new ItemStack(Items.WHEAT, 64));
                    shops.onBuy(p, new ShopPayloads.Buy(token, 1, 64));
                    helper.assertTrue(Fragments.in(p) == 3, "fragments: " + Fragments.in(p));
                    helper.assertTrue(p.getInventory().countItem(Items.WHEAT) == 4, "wheat is left wrong");
                    p.getInventory().add(new ItemStack(Items.EMERALD, 2)); // from before: worth the same
                    Fragments.take(p, 2);
                    shops.onBuy(p, new ShopPayloads.Buy(token, 0, 1));
                    helper.assertTrue(p.getInventory().countItem(Items.BREAD) == 6, "no bread");
                    helper.assertTrue(
                            Fragments.in(p) == 0 && p.getInventory().countItem(Items.EMERALD) == 0, "paid wrong");
                    helper.assertTrue(offers.getFirst().getUses() == 1, "the villager does not know of it");
                    shops.onBuy(p, new ShopPayloads.Buy(token, -1, 0));
                    helper.assertTrue(!v.isTrading(), "still held up");
                    p.server.getPlayerList().remove(p);
                })
                .thenSucceed();
    }
}
