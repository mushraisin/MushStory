package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.Action;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.ProjectDef;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Inventories;
import dev.mce.runtime.story.StoryProgress;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D65: actions that wait, characters that are sent somewhere, and a world that is as before after a reset. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ActionGameTests {
    private ActionGameTests() {}

    private static void run(ServerPlayer p, String json) {
        Action a = Action.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                .getOrThrow();
        Actions.run(p, List.of(a), "trigger gtw:test");
    }

    @GameTest(template = "lead", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void theWorldIsAsBeforeAfterAReset(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 2; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        BlockPos chest = new BlockPos(1, 1, 2), other = new BlockPos(3, 1, 2);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(3, new ItemStack(Items.BREAD, 5));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 start = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.moveTo(start.x, start.y, start.z);
        Vec3 zero = Vec3.atBottomCenterOf(helper.absolutePos(BlockPos.ZERO));
        AnchorStore.get(player.server)
                .put("gtw", new AnchorStore.Anchor(helper.getLevel().dimension(), zero.x, zero.y, zero.z, -90));
        NpcEntity npc = MceServices.get()
                .npcs()
                .spawn(helper.getLevel(), ResourceLocation.parse("gtw:walker"), start.add(1, 0, 0), 0);
        npc.setHome(npc.position());
        String gold = "{'type':'block','pos':[%d,1,2],'anchor':'gtw','block':'minecraft:gold_block'}";
        run(player, String.format(gold, 1));
        run(player, String.format(gold, 3));
        run(player, "{'type':'later','ticks':15,'do':[" + String.format(gold, 5) + "]}");
        run(player, "{'type':'check','if':false,'then':[" + String.format(gold, 6) + "],'else':[]}");
        run(
                player,
                "{'type':'walk','npc':'gtw:walker','pos':[5,1,0],'anchor':'gtw','then':[" + String.format(gold, 4)
                        + "]}");
        helper.assertBlockPresent(Blocks.GOLD_BLOCK, chest);
        helper.assertBlockNotPresent(Blocks.GOLD_BLOCK, new BlockPos(5, 1, 2));
        helper.runAfterDelay(20, () -> helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(5, 1, 2)));
        helper.runAfterDelay(120, () -> {
            helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(4, 1, 2)); // the walker has come
            helper.assertTrue(npc.position().distanceTo(start) > 3, "did not walk: " + npc.position());
            helper.assertBlockNotPresent(Blocks.GOLD_BLOCK, new BlockPos(6, 1, 2));
            helper.setBlock(other, Blocks.DIRT); // somebody builds there
            MceServices.get().progress().world().restore(player.server, "gtw");
            helper.assertBlockPresent(Blocks.CHEST, chest);
            helper.assertTrue(
                    ((ChestBlockEntity) helper.getBlockEntity(chest)).getItem(3).getCount() == 5, "the chest is empty");
            helper.assertBlockPresent(Blocks.DIRT, other);
            helper.assertBlockNotPresent(Blocks.GOLD_BLOCK, new BlockPos(5, 1, 2));
            helper.assertTrue(npc.position().distanceTo(start) < 1.5, "not back: " + npc.position());
            npc.discard();
            AnchorStore.get(player.server).remove("gtw");
            player.getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }

    @GameTest(template = "lead", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void timersRunOutAndShopsSell(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var progress = MceServices.get().progress();
        gtshop(player, "{'type':'timer','ticks':20,'do':[{'type':'give','item':'minecraft:apple'}]}");
        gtshop(player, "{'type':'timer','name':'other','ticks':20,'do':[{'type':'give','item':'minecraft:stone'}]}");
        gtshop(player, "{'type':'timer_stop','name':'other'}");
        String shop = "{'type':'shop','text':'mce.story.gtw.shop','goods':["
                + "{'item':'minecraft:bread','count':3,'pay':'minecraft:emerald','price':2,'limit':2}]}";
        gtshop(player, shop);
        int token = progress.shops().token(player.getUUID());
        player.getInventory().add(new ItemStack(Items.EMERALD, 1));
        progress.shops().onBuy(player, new ShopPayloads.Buy(token, 0, 1));
        helper.assertTrue(has(player, "bread") == 0, "sold for too little");
        player.getInventory().add(new ItemStack(Items.EMERALD, 9));
        for (int i = 0; i < 3; i++) progress.shops().onBuy(player, new ShopPayloads.Buy(token, 0, 1));
        progress.shops().onBuy(player, new ShopPayloads.Buy(token, 7, 1)); // there is no such thing
        progress.shops().onBuy(player, new ShopPayloads.Buy(token + 1, 0, 1));
        helper.assertTrue(has(player, "bread") == 6, "the limit does not hold: " + has(player, "bread"));
        helper.assertTrue(has(player, "emerald") == 6, "paid wrong: " + has(player, "emerald"));
        helper.assertTrue(has(player, "apple") == 0, "the time is up too soon");
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(has(player, "apple") == 1, "the time is not up");
            helper.assertTrue(has(player, "stone") == 0, "a stopped timer went on");
            progress.forget(player, "gtshop");
            player.getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }

    /** A story of its own: what is reset here must not touch the other tests. */
    private static void gtshop(ServerPlayer p, String json) {
        Action a = Action.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                .getOrThrow();
        Actions.run(p, List.of(a), "trigger gtshop:test");
    }

    /** D69: slow until the place is reached, then as before; what was to happen there happens once. */
    @GameTest(template = "lead", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void theWoundedComeToAPlace(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) helper.setBlock(new BlockPos(x, 0, 0), Blocks.STONE);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 start = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.moveTo(start.x, start.y, start.z);
        var moves = MceServices.get().progress().moves();
        double usual = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        gtshop(
                player,
                "{'type':'move','gait':'mce:limp','speed':0.5,'pos':[5,0,0],'radius':1,"
                        + "'then':[{'type':'give','item':'minecraft:apple'}]}");
        helper.runAfterDelay(10, () -> {
            double slow = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(Math.abs(slow - usual / 2) < 1e-4, "not slow: " + slow + " of " + usual);
            helper.assertTrue(moves.moves(player.getUUID()) && has(player, "apple") == 0, "it is over too soon");
            player.moveTo(start.x + 5, start.y, start.z);
        });
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(has(player, "apple") == 1, "nothing happened at the place");
            helper.assertTrue(!moves.moves(player.getUUID()), "still wounded");
            double now = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(Math.abs(now - usual) < 1e-6, "still slow: " + now);
            gtshop(player, "{'type':'move','speed':0.5}");
            var all = MceServices.get().progress();
            gtshop(player, "{'type':'heart','rate':120}");
            helper.assertTrue(all.heartBeats(player.getUUID()) && all.save().has("hearts"), "the heart is not heard");
            gtshop(player, "{'type':'heart_stop'}");
            helper.assertTrue(!all.heartBeats(player.getUUID()), "the heart does not calm down");
            gtshop(player, "{'type':'heart'}");
            MceServices.get().progress().forget(player, "gtshop");
            helper.assertTrue(!moves.moves(player.getUUID()), "a reset leaves the player wounded");
            helper.assertTrue(!all.heartBeats(player.getUUID()), "a reset leaves the heart");
            player.getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }

    private static int has(ServerPlayer p, String item) {
        return Inventories.count(p, new IdOrTag(ResourceLocation.withDefaultNamespace(item), false));
    }

    /** A story with autoStart begins once for a player, and not again when they come back. */
    @GameTest(template = "lead", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void aStoryBeginsByItselfOnce(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ProjectDef story = ProjectDef.CODEC
                .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString(("{'id':'gtauto:main','title':'mce.story.gtauto.t',"
                                        + "'version':'1.0.0','autoStart':true,'start':{'quest':'gtauto:any'}}")
                                .replace('\'', '"')))
                .getOrThrow();
        StoryRegistry e = StoryRegistry.EMPTY;
        StoryRegistry only = new StoryRegistry(
                Map.of(story.id(), story),
                e.variables(),
                e.dialogues(),
                e.scenes(),
                e.npcs(),
                e.quests(),
                e.triggers(),
                e.animations(),
                e.notes(),
                e.realms(),
                e.roles(),
                e.folks(),
                e.panels(),
                e.effects(),
                e.lang(),
                e.report(),
                1);
        int[] began = {0};
        StoryProgress progress = new StoryProgress(() -> only, (p, what) -> began[0]++);
        progress.onLogin(player);
        StoryProgress[] now = {progress}; // changed here: the game cannot be told of new ticks while it goes through them
        helper.onEachTick(() -> now[0].tick(player.server));
        helper.runAfterDelay(20, () -> helper.assertTrue(began[0] == 0, "too soon"));
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(began[0] == 1, "began " + began[0]);
            StoryProgress back = new StoryProgress(() -> only, (p, what) -> began[0]++);
            back.load(progress.save());
            back.onLogin(player);
            now[0] = back;
        });
        helper.runAfterDelay(110, () -> {
            helper.assertTrue(began[0] == 1, "it began again");
            player.getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }
}
