package dev.mce.gametest;

import com.google.gson.JsonParser;
import dev.mce.MceMod;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Journey;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.trigger.TriggerService;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D132: a story goes on from what the player does, carries and when they come, without any place. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TriggerGameTests {
    private TriggerGameTests() {}

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void deedsAndThingsSetTheStoryGoing(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        TriggerService t = service(
                helper,
                "{'when':'does','does':'eat','of':'minecraft:bread','count':2,'repeat':'always','actions':[{'type':'give','item':'minecraft:stick'}]}",
                "{'when':'has','of':'minecraft:diamond','count':3,'repeat':'always','actions':[{'type':'give','item':'minecraft:feather'}]}",
                "{'when':'join','repeat':'always','actions':[{'type':'give','item':'minecraft:flint'}]}");
        var server = helper.getLevel().getServer();
        t.check(server);
        p.tickCount = 50;
        t.check(server);
        t.check(server);
        helper.assertTrue(has(p, Items.FLINT) == 1, "coming into the world happens once: " + has(p, Items.FLINT));
        t.did(p, Deed.Does.EAT, Items.BREAD.builtInRegistryHolder(), 1, false);
        t.did(p, Deed.Does.EAT, Items.APPLE.builtInRegistryHolder(), 1, false);
        t.check(server);
        helper.assertTrue(has(p, Items.STICK) == 0, "an apple is no bread");
        TriggerService again = service(
                helper,
                "{'when':'does','does':'eat','of':'minecraft:bread','count':2,'repeat':'always','actions':[{'type':'give','item':'minecraft:stick'}]}");
        again.load(t.save());
        again.did(p, Deed.Does.EAT, Items.BREAD.builtInRegistryHolder(), 1, false);
        again.check(server);
        again.check(server);
        helper.assertTrue(has(p, Items.STICK) == 1, "two loaves, the first before a save: " + has(p, Items.STICK));
        p.getInventory().add(new ItemStack(Items.DIAMOND, 2));
        t.check(server);
        helper.assertTrue(has(p, Items.FEATHER) == 0, "two diamonds are not three");
        p.getInventory().add(new ItemStack(Items.DIAMOND, 2));
        t.check(server);
        t.check(server);
        helper.assertTrue(has(p, Items.FEATHER) == 1, "three diamonds count once: " + has(p, Items.FEATHER));
        server.getPlayerList().remove(p);
        helper.succeed();
    }

    /** D137: the first event of a story made while the author is in the world is not used up by the author. */
    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void aNewBeginningWaitsForTheNextLogin(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.tickCount = 500;
        TriggerService t = service(helper, "{'when':'join','actions':[{'type':'give','item':'minecraft:flint'}]}");
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("gt", "on0");
        var server = helper.getLevel().getServer();
        t.written(p, id);
        t.check(server);
        t.check(server);
        helper.assertTrue(has(p, Items.FLINT) == 0, "it happened while it was being made");
        t.trial(p, id);
        t.trial(p, id);
        helper.assertTrue(has(p, Items.FLINT) == 2, "a trial works every time: " + has(p, Items.FLINT));
        TriggerService next = service(helper, "{'when':'join','actions':[{'type':'give','item':'minecraft:flint'}]}");
        next.load(t.save());
        p.tickCount = 1;
        next.check(server);
        p.tickCount = 50;
        next.check(server);
        next.check(server);
        helper.assertTrue(has(p, Items.FLINT) == 3, "it comes at the next login, once: " + has(p, Items.FLINT));
        server.getPlayerList().remove(p);
        helper.succeed();
    }

    /** D178: words in the chat, a signal of the story, and how long ago something was. */
    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void wordsAndSignals(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        TriggerService t = service(
                helper,
                "{'when':'says','of':'Moth, lamp','repeat':'always','actions':[{'type':'give','item':'minecraft:stick'}]}",
                "{'when':'signal','of':'go','repeat':'always','actions':[{'type':'give','item':'minecraft:feather'}]}");
        ResourceLocation says = ResourceLocation.fromNamespaceAndPath("gt", "on0");
        var server = helper.getLevel().getServer();
        t.says(p, "nothing here");
        t.signal(p, new Journey.Signal("stop", false));
        t.check(server);
        helper.assertTrue(has(p, Items.STICK) + has(p, Items.FEATHER) == 0, "other words, another signal");
        helper.assertTrue(!t.happened(p, says) && t.since(p, says) > 1000, "it has not happened");
        t.says(p, "look, a MOTH!");
        t.signal(p, new Journey.Signal("go", false));
        t.check(server);
        t.check(server);
        helper.assertTrue(has(p, Items.STICK) == 1 && has(p, Items.FEATHER) == 1, "each of them once");
        TriggerService again = service(helper, "{'when':'says','of':'moth','actions':[{'type':'give','item':'minecraft:stick'}]}");
        again.load(t.save());
        helper.assertTrue(again.happened(p, says) && again.since(p, says) == 0, "it is remembered");
        server.getPlayerList().remove(p);
        helper.succeed();
    }

    /** D202: advancements, points and the command are how other mods and data packs talk with a story. */
    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void otherModsAreHeard(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        TriggerService t = service(
                helper,
                "{'when':'fact','require':{'fn':'advancement','is':'minecraft:story/mine_diamond'},'actions':[{'type':'give','item':'minecraft:stick'}]}",
                "{'when':'fact','require':{'op':'>=','args':[{'fn':'score','board':'gt_points'},5]},'actions':[{'type':'give','item':'minecraft:feather'}]}",
                "{'when':'fact','require':{'all':[{'fn':'mod','is':'mce'},{'not':{'fn':'mod','is':'no_such_mod'}}]},'actions':[{'type':'give','item':'minecraft:flint'}]}");
        var server = helper.getLevel().getServer();
        var commands = server.getCommands();
        var source = p.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        t.check(server);
        helper.assertTrue(has(p, Items.STICK) + has(p, Items.FEATHER) == 0, "nothing has happened");
        helper.assertTrue(has(p, Items.FLINT) == 1, "one mod is there, the other is not");
        commands.performPrefixedCommand(source, "advancement grant @s only minecraft:story/mine_diamond");
        commands.performPrefixedCommand(source, "scoreboard objectives add gt_points dummy");
        commands.performPrefixedCommand(source, "scoreboard players set @s gt_points 5");
        t.check(server);
        commands.performPrefixedCommand(source, "scoreboard objectives remove gt_points");
        helper.assertTrue(has(p, Items.STICK) == 1, "the advancement");
        helper.assertTrue(has(p, Items.FEATHER) == 1, "the points");
        server.getPlayerList().remove(p);
        helper.succeed();
    }

    private static int has(ServerPlayer p, Item what) {
        return p.getInventory().countItem(what);
    }

    private static TriggerService service(GameTestHelper helper, String... all) {
        List<RawFile> files = new java.util.ArrayList<>();
        for (int i = 0; i < all.length; i++)
            files.add(new RawFile(
                    ResourceLocation.fromNamespaceAndPath("gt", "on" + i),
                    FileKind.TRIGGER,
                    RawFile.Origin.DATAPACK,
                    "gametest",
                    Optional.of(JsonParser.parseString("{'schemaVersion':1," + all[i].substring(1))),
                    Optional.empty()));
        StoryRegistry r = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(files, 1);
        helper.assertTrue(
                r.triggers().size() == all.length, "did not load: " + r.report().issues());
        return new TriggerService(() -> r, p -> false, p -> false);
    }
}
