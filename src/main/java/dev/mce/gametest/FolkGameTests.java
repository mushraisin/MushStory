package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.load.FileKind;
import dev.mce.data.model.Action;
import dev.mce.data.model.React.On;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.story.Actions;
import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Characters who belong together (D281): what they think, and how they hear of a deed. */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class FolkGameTests {
    private FolkGameTests() {}

    private static RemovalGameTests.Story story(GameTestHelper h, String ns, String folk) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(h, ns);
        NpcPlaces.clear(s.server(), id -> id.getNamespace().equals(ns)); // from a test that has failed
        for (int x = 0; x < 20; x++) for (int z = 0; z < 5; z++) h.setBlock(x, 0, z, Blocks.STONE);
        s.save(FileKind.NPC, "ann", "{'name':'mce.story.NS.ann.text','model':{'kind':'player'}}");
        s.save(FileKind.FOLK, "town", "{'name':'mce.story.NS.town.text','members':['NS:kai','NS:ann']," + folk + "}");
        return s;
    }

    private static NpcEntity stands(GameTestHelper h, RemovalGameTests.Story s, String who, double x) {
        Vec3 at = h.absoluteVec(new Vec3(x, 1, 2.5));
        return MceServices.get().npcs().spawn(s.p().serverLevel(), s.id(who), at, 180);
    }

    private static double much(RemovalGameTests.Story s, String folk) {
        return MceServices.get().progress().folks().much(s.p().getUUID(), s.id(folk));
    }

    private static boolean news(RemovalGameTests.Story s) {
        return MceServices.get().progress().folks().news(s.p().getUUID(), s.id("town"));
    }

    private static void hit(RemovalGameTests.Story s, NpcEntity npc) {
        MceServices.get().progress().folks().seen(s.p(), On.HIT, npc, ItemStack.EMPTY);
    }

    private static void end(RemovalGameTests.Story s, NpcEntity... all) {
        try {
            for (NpcEntity n : all) n.discard();
            s.end();
        } catch (IOException e) {
            s.helper().fail(e.toString());
        }
    }

    private static void run(RemovalGameTests.Story s, String json) {
        Action a = Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json.replace("NS", s.ns()))).getOrThrow();
        Actions.run(s.p(), List.of(a), s.ns() + ":test");
    }

    /** All know at once; their enemies think the better of the player for it, and the next step does what it does. */
    @GameTest(template = "empty", batch = "folk_once", timeoutTicks = 200)
    public static void allKnowAtOnce(GameTestHelper h) throws IOException {
        RemovalGameTests.Story s = story(h, "gtfolkonce", "'start':50");
        s.save(FileKind.FOLK, "robbers", "{'name':'mce.story.NS.robbers.text','members':[]}");
        s.save(FileKind.FOLK, "town", "{'name':'mce.story.NS.town.text','members':['NS:kai','NS:ann'],"
                + "'others':[{'folk':'NS:robbers','share':-0.5}],'deeds':[{'to':'hit','much':-20}],"
                + "'steps':[{'name':'mce.story.NS.bad.text','talks':false,'then':[{'type':'quest','quest':'NS:wood','action':'start'}]},{'from':40,'name':'mce.story.NS.good.text'}]}");
        NpcEntity kai = stands(h, s, "kai", 3.5);
        var folks = MceServices.get().progress().folks();
        h.runAfterDelay(5, () -> {
            s.is(much(s, "town") == 50 && folks.shuns(s.p(), s.id("kai")).isEmpty(), "it does not begin in the middle");
            s.p().attack(kai);
            s.is(much(s, "town") == 30, "a blow was not seen: " + much(s, "town"));
            s.is(much(s, "robbers") == 60, "their enemies think " + much(s, "robbers"));
            s.is(folks.shuns(s.p(), s.id("kai")).isPresent(), "they still talk");
            s.is(MceServices.get().quests().state(s.p().getUUID(), s.id("wood")).equals("active"), "the step does nothing");
            run(s, "{'type':'standing','folk':'NS:town','set':90}");
            s.is(much(s, "town") == 90 && much(s, "robbers") == 30, "set: " + much(s, "town") + ", " + much(s, "robbers"));
            end(s, kai);
            h.succeed();
        });
    }

    /** Who is thought well of pays less, whoever is not pays more (D281). */
    @GameTest(template = "empty", batch = "folk_prices", timeoutTicks = 100)
    public static void opinionChangesPrices(GameTestHelper h) throws IOException {
        RemovalGameTests.Story s = story(h, "gtfolkprices", "'start':50");
        s.save(FileKind.FOLK, "town", "{'name':'mce.story.NS.town.text','members':['NS:kai'],'start':50,"
                + "'steps':[{'name':'mce.story.NS.bad.text','prices':200},{'from':40,'name':'mce.story.NS.usual.text'},{'from':80,'name':'mce.story.NS.good.text','prices':50}]}");
        h.runAfterDelay(5, () -> {
            int[] paid = new int[3];
            int[] much = {10, 50, 90};
            for (int i = 0; i < 3; i++) {
                s.p().getInventory().clearContent();
                s.p().getInventory().add(new ItemStack(Items.GOLD_INGOT, 64));
                run(s, "{'type':'standing','folk':'NS:town','set':" + much[i] + "}");
                run(s, "{'type':'shop','text':'mce.story.NS.shop.text','npc':'NS:kai','goods':[{'item':'minecraft:bread','pay':'minecraft:gold_ingot','price':10}]}");
                var shops = MceServices.get().progress().shops();
                shops.onBuy(s.p(), new ShopPayloads.Buy(shops.token(s.p().getUUID()), 0, 1));
                paid[i] = 64 - s.p().getInventory().countItem(Items.GOLD_INGOT);
            }
            s.is(paid[0] == 20 && paid[1] == 10 && paid[2] == 5, "paid " + java.util.Arrays.toString(paid));
            end(s);
            h.succeed();
        });
    }

    /** Who was struck goes to the other one and tells; nobody knows before. Then the witness goes back. */
    @GameTest(template = "empty", batch = "folk_word", timeoutTicks = 900)
    public static void theWitnessGoesAndTells(GameTestHelper h) throws IOException {
        RemovalGameTests.Story s = story(h, "gtfolkword", "'news':'by_word','late':40,'deeds':[{'to':'hit','much':-20,'says':'mce.story.NS.told.text'}]");
        NpcEntity kai = stands(h, s, "kai", 3.5), ann = stands(h, s, "ann", 14.5);
        Vec3 home = kai.position();
        h.startSequence()
                .thenExecuteAfter(20, () -> {
                    hit(s, kai);
                    s.is(news(s) && much(s, "town") == 50, "it is known before it is told");
                })
                .thenWaitUntil(() -> h.assertTrue(kai.distanceTo(ann) < 4, "still on the way: " + kai.distanceTo(ann)))
                .thenExecute(() -> s.is(much(s, "town") == 50, "it is known before it is told"))
                .thenWaitUntil(() -> h.assertTrue(much(s, "town") == 30 && !news(s), "not told: " + much(s, "town")))
                .thenWaitUntil(() -> h.assertTrue(kai.position().distanceTo(home) < 1.5, "not back: " + kai.position().distanceTo(home)))
                .thenExecute(() -> end(s, kai, ann))
                .thenSucceed();
    }

    /** The player comes between: a talk with the witness, whoever it is, and a word to keep silent. */
    @GameTest(template = "empty", batch = "folk_caught", timeoutTicks = 600)
    public static void theWitnessCanBeStopped(GameTestHelper h) throws IOException {
        RemovalGameTests.Story s = story(h, "gtfolkhush",
                "'news':'by_word','deeds':[{'to':'hit','much':-20}]");
        s.save(FileKind.DIALOGUE, "please", "{'entry':'a','nodes':[{'id':'a','type':'line','speaker':'mce:them','text':'mce.story.NS.please.text','next':'b'},"
                + "{'id':'b','type':'do','do':[{'type':'standing','folk':'NS:town','hush':true}],'next':'end'},{'id':'end','type':'end'}]}");
        s.save(FileKind.FOLK, "town", "{'name':'mce.story.NS.town.text','members':['NS:kai','NS:ann'],'news':'by_word','deeds':[{'to':'hit','much':-20}],"
                + "'caught':[{'type':'dialogue','dialogue':'NS:please'}]}");
        NpcEntity kai = stands(h, s, "kai", 3.5), ann = stands(h, s, "ann", 18.5);
        var talks = MceServices.get().dialogues();
        h.startSequence()
                .thenExecuteAfter(20, () -> hit(s, kai))
                .thenExecuteAfter(30, () -> {
                    s.is(news(s), "nobody goes");
                    s.p().moveTo(kai.getX() + 1, kai.getY(), kai.getZ());
                    kai.interact(s.p(), InteractionHand.MAIN_HAND);
                    s.is(talks.inDialogue(s.p().getUUID()), "the witness says nothing");
                    var line = (dev.mce.data.model.DialogueNode.Line) talks.session(s.p().getUUID()).orElseThrow().node().orElseThrow();
                    s.is(line.speaker().filter(s.id("kai")::equals).isPresent(), "said by " + line.speaker());
                    talks.onAdvance(s.p(), new dev.mce.runtime.net.DialoguePayloads.Advance(talks.session(s.p().getUUID()).orElseThrow().token(), false));
                })
                .thenExecuteAfter(200, () -> {
                    s.is(!news(s) && much(s, "town") == 50, "it was told all the same: " + much(s, "town"));
                    end(s, kai, ann);
                })
                .thenSucceed();
    }

    /** Nobody is there to hear it: after a while all know anyway, also when the world was closed meanwhile. */
    @GameTest(template = "empty", batch = "folk_late", timeoutTicks = 400)
    public static void itIsKnownInTheEnd(GameTestHelper h) throws IOException {
        RemovalGameTests.Story s = story(h, "gtfolklate", "'news':'by_word','late':4,'deeds':[{'to':'hit','much':-20}]");
        NpcEntity kai = stands(h, s, "kai", 3.5);
        h.startSequence()
                .thenExecuteAfter(10, () -> hit(s, kai))
                .thenExecuteAfter(30, () -> {
                    s.is(news(s) && much(s, "town") == 50, "too early");
                    var folks = MceServices.get().progress().folks();
                    var kept = folks.save();
                    folks.clear();
                    s.is(!news(s), "not forgotten");
                    folks.load(kept);
                    s.is(news(s), "the witness was not kept");
                })
                .thenWaitUntil(() -> h.assertTrue(much(s, "town") == 30, "nobody knows it"))
                .thenExecute(() -> end(s, kai))
                .thenSucceed();
    }
}
