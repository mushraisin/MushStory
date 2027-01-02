package dev.mce.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.model.Action;
import dev.mce.data.model.NpcDef;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcTurns;
import dev.mce.runtime.play.BondRun;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryTold;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a story can ask about the world, the player and what was before (D176, D178). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class ConditionGameTests {
    private ConditionGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        return p;
    }

    private static boolean is(ServerPlayer p, String condition) {
        var e = ExprCodec.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(condition))
                .getOrThrow();
        var again = ExprCodec.CODEC.encodeStart(JsonOps.INSTANCE, e).getOrThrow();
        if (!ExprCodec.CODEC.parse(JsonOps.INSTANCE, again).getOrThrow().equals(e))
            throw new IllegalStateException("written otherwise than read: " + again);
        return Evaluator.test(e, MceServices.get().npcs().context(p));
    }

    private static void check(GameTestHelper helper, ServerPlayer p, boolean wanted, String... all) {
        for (String c : all) helper.assertTrue(is(p, c) == wanted, c + " is not " + wanted);
    }

    private static void run(ServerPlayer p, String where, String action) {
        Actions.run(
                p,
                List.of(Action.CODEC
                        .parse(JsonOps.INSTANCE, JsonParser.parseString(action))
                        .getOrThrow()),
                where);
    }

    @GameTest(template = "empty", batch = "weather", timeoutTicks = 2400)
    public static void theWeatherAndTheTime(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ServerLevel level = helper.getLevel();
        long time = level.getDayTime();
        level.setDayTime(24000L * 8 + 18000);
        level.setRainLevel(0);
        check(helper, p, true, "{'fn':'weather','is':'clear'}", "{'fn':'moon','is':'full'}");
        check(helper, p, true, "{'op':'==','args':[{'fn':'day'},9]}", "{'fn':'hour','from':20,'to':5}");
        level.setRainLevel(1);
        String falls = level.getBiome(p.blockPosition()).value().hasPrecipitation() ? "rain" : "";
        check(helper, p, !falls.isEmpty(), "{'fn':'weather','is':'rain'}");
        check(helper, p, false, "{'fn':'weather','is':'clear'}", "{'fn':'weather','is':'thunder'}");
        run(
                p,
                "gtwait:rain",
                "{'type':'later','until':{'fn':'weather','is':'clear'},'do':[{'type':'give','item':'minecraft:stick'}]}");
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 0, "it did not wait");
            level.setRainLevel(0);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "it still waits");
            level.setDayTime(time);
            p.server.getPlayerList().remove(p);
        });
    }

    @GameTest(template = "empty")
    public static void thePlayerAndThings(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        check(helper, p, false, "{'fn':'holds','item':'minecraft:torch'}", "{'fn':'wears','item':'#minecraft:head_armor'}");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        check(helper, p, true, "{'fn':'holds','item':'minecraft:torch'}", "{'fn':'wears','item':'#minecraft:head_armor'}");
        p.setHealth(p.getMaxHealth() / 4);
        check(helper, p, true, "{'op':'==','args':[{'fn':'health'},25]}", "{'op':'==','args':[{'fn':'talked','npc':'gt:no'},0]}");
        p.setShiftKeyDown(true);
        check(helper, p, true, "{'fn':'doing','is':'sneaks'}");
        check(helper, p, false, "{'fn':'doing','is':'swims'}", "{'fn':'spot','is':'water'}", "{'fn':'spot','is':'deep'}");
        String dimension = p.level().dimension().location().toString();
        check(helper, p, true, "{'fn':'dimension','is':'" + dimension + "'}");
        check(helper, p, true, "{'op':'>=','args':[{'fn':'luck'},1]}", "{'op':'<=','args':[{'fn':'luck'},100]}");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    /** At {@code b}, as a story writes it. */
    private static String at(BlockPos b, String fn, String more) {
        return "{'fn':'" + fn + "','pos':[" + (b.getX() + 0.5) + "," + (b.getY() + 0.5) + "," + (b.getZ() + 0.5) + "]"
                + more + "}";
    }

    @GameTest(template = "empty")
    public static void whatStandsAtAPlace(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ServerLevel level = helper.getLevel();
        BlockPos lever = helper.absolutePos(new BlockPos(2, 1, 2)), chest = lever.east(), door = lever.south();
        level.setBlockAndUpdate(lever.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(
                lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(door, Blocks.OAK_TRAPDOOR.defaultBlockState());
        String bread = ",'item':'minecraft:bread','count':3";
        String[] all = {
            at(lever, "powered", ""),
            at(lever, "block_at", ",'block':'minecraft:lever[powered=true]'"),
            at(door, "open_at", ""),
            at(chest, "chest_has", bread),
            at(lever.above(), "lies", bread + ",'range':2"),
            at(lever, "npc_at", ",'npc':'gt:stands','range':2")
        };
        check(helper, p, false, all);
        check(helper, p, true, at(lever, "block_at", ",'block':'minecraft:lever'"));
        level.setBlockAndUpdate(lever, level.getBlockState(lever).setValue(LeverBlock.POWERED, true));
        level.setBlockAndUpdate(
                door,
                level.getBlockState(door)
                        .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN, true));
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(4, new ItemStack(Items.BREAD, 3));
        Vec3 above = lever.above().getCenter();
        level.addFreshEntity(new ItemEntity(level, above.x, above.y, above.z, new ItemStack(Items.BREAD, 3), 0, 0, 0));
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), level);
        npc.setNpcId(ResourceLocation.parse("gt:stands"));
        npc.moveTo(above.x, above.y, above.z, 0, 0);
        level.addFreshEntity(npc);
        check(helper, p, true, all);
        check(helper, p, true, at(p.blockPosition(), "player_at", ",'range':2"));
        check(helper, p, false, at(p.blockPosition().east(9), "player_at", ",'range':2"));
        npc.discard();
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void whatWasSaidIsRemembered(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        String talked = "{'op':'==','args':[{'fn':'talked','npc':'gt:he'},1]}",
                heard = "{'fn':'heard','dialogue':'gt:talk'}",
                chose = "{'fn':'chose','answer':'gt:talk.yes'}",
                never = "{'op':'>','args':[{'fn':'away','npc':'gt:he'},1000]}";
        check(helper, p, false, talked, heard, chose);
        check(helper, p, true, never);
        StoryTold told = MceServices.get().progress().told();
        told.over(p, ResourceLocation.parse("gt:talk"), Set.of(ResourceLocation.parse("gt:he")));
        told.chose(p, StoryTold.answer("mce.story.gt.talk.yes"));
        check(helper, p, true, talked, heard, chose);
        check(helper, p, false, never);
        JsonArray saved = told.save();
        told.forget(p, "gt");
        check(helper, p, false, talked, heard, chose);
        told.load(saved);
        check(helper, p, true, talked, heard, chose);
        told.forget(p, "gt");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    /** Which of several talks begins and what a character looks like is decided for each player (D179). */
    @GameTest(template = "empty")
    public static void talksAndLooksByTheStory(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        String model = "{'kind':'player','skin':'minecraft:textures/entity/player/wide/kai.png'}";
        NpcDef d = NpcDef.CODEC
                .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString("{'name':'mce.story.gt.a','model':" + model
                                + ",'dialogue':'gt:usual','talks':[{'dialogue':'gt:hurt','require':{'op':'<','args':[{'fn':'health'},50]}},"
                                + "{'dialogue':'gt:first','often':'once','mark':true}],"
                                + "'looks':[{'require':{'fn':'holds','item':'minecraft:clock'},'name':'mce.story.gt.b','model':"
                                + model + "}]}"))
                .getOrThrow();
        StoryTold told = MceServices.get().progress().told();
        helper.assertTrue(NpcTurns.next(p, d).orElseThrow().mark(), "the first talk is not offered");
        told.over(p, ResourceLocation.parse("gt:first"), Set.of());
        helper.assertTrue(NpcTurns.next(p, d).isEmpty(), "told once more");
        p.setHealth(5);
        helper.assertTrue(
                NpcTurns.next(p, d).orElseThrow().dialogue().getPath().equals("hurt"), "does not see that one is hurt");
        helper.assertTrue(NpcTurns.seen(p, d) == d, "another look without a reason");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CLOCK));
        helper.assertTrue(NpcTurns.seen(p, d).name().endsWith(".b"), "looks and is called as before");
        told.forget(p, "gt");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    /** The mistake of the hall: the same words told twice changed the relation twice. */
    @GameTest(template = "empty")
    public static void theSameDeedCountsOnce(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ResourceLocation npc = ResourceLocation.parse("gtbond:he");
        String more = "{'type':'bond','npc':'gtbond:he','add':10}";
        run(p, "dialogue gtbond:talk#a", "{'type':'bond','npc':'gtbond:he','set':40}");
        run(p, "dialogue gtbond:talk#b", more);
        run(p, "dialogue gtbond:talk#b", more);
        helper.assertTrue(BondRun.of(p.getUUID(), npc) == 50, "told twice: " + BondRun.of(p.getUUID(), npc));
        run(p, "dialogue gtbond:talk#c", more);
        helper.assertTrue(BondRun.of(p.getUUID(), npc) == 60, "other words count: " + BondRun.of(p.getUUID(), npc));
        String always = "{'type':'bond','npc':'gtbond:he','add':5,'often':'always'}";
        run(p, "dialogue gtbond:talk#d", always);
        run(p, "dialogue gtbond:talk#d", always);
        helper.assertTrue(BondRun.of(p.getUUID(), npc) == 70, "always counts: " + BondRun.of(p.getUUID(), npc));
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    /** What a character does and holds (D245). */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void whatACharacterDoes(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        for (int x = 0; x < 8; x++) helper.setBlock(new BlockPos(x, 0, 2), Blocks.STONE);
        var npc = MceServices.get()
                .npcs()
                .spawn(
                        helper.getLevel(),
                        net.minecraft.resources.ResourceLocation.parse("gtdoes:one"),
                        helper.absoluteVec(new Vec3(1.5, 1, 2.5)),
                        0);
        String does = "{'fn':'npc_does','npc':'gtdoes:one','is':'%s'}", lamp = "{'fn':'npc_holds','npc':'gtdoes:one','item':'minecraft:lantern'}";
        int[] age = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(npc.tickCount >= 5, "the land is not awake yet"))
                .thenExecute(() -> {
                    age[0] = npc.tickCount;
                    check(helper, p, true, does.formatted("stands"));
                    check(helper, p, false, lamp, does.formatted("walks"), does.formatted("fights"));
                    npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.LANTERN));
                    check(helper, p, true, lamp);
                    npc.motion().walkTo(helper.absoluteVec(new Vec3(6.5, 1, 2.5)), 0.8);
                })
                .thenWaitUntil(() -> helper.assertTrue(npc.tickCount >= age[0] + 4, "it does not go on"))
                .thenExecute(() -> {
                    check(helper, p, true, does.formatted("walks"));
                    npc.discard();
                })
                .thenSucceed();
    }

    /** A character puts things on, takes them off, and looks as before when the story begins anew (D249). */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void putsClothesOn(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        helper.setBlock(new BlockPos(2, 0, 2), Blocks.STONE);
        var npc = MceServices.get()
                .npcs()
                .spawn(
                        helper.getLevel(),
                        net.minecraft.resources.ResourceLocation.parse("gtwears:one"),
                        helper.absoluteVec(new Vec3(2.5, 1, 2.5)),
                        0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        MceServices.get().npcs().find(p, npc.npcId().get(), 8).isPresent(), "not seen yet"))
                .thenExecute(() -> {
                    run(p, "gtwears", "{'type':'wear','npc':'gtwears:one','wears':['minecraft:iron_boots','minecraft:lantern']}");
                    helper.assertTrue(npc.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS), "no boots");
                    helper.assertTrue(npc.getItemBySlot(EquipmentSlot.HEAD).is(Items.LANTERN), "nothing on the head");
                    run(p, "gtwears", "{'type':'wear','npc':'gtwears:one'}");
                    helper.assertTrue(npc.getItemBySlot(EquipmentSlot.FEET).isEmpty(), "still has boots on");
                    run(p, "gtwears", "{'type':'wear','npc':'gtwears:one','wears':['minecraft:iron_boots']}");
                    run(p, "gtwears", "{'type':'face','npc':'gtwears:one','mood':'sad'}");
                    run(p, "gtwears", "{'type':'face','npc':'gtwears:one','mood':'angry','seconds':0.5}");
                    helper.assertTrue(npc.looks().equals("angry"), "is not angry");
                })
                .thenWaitUntil(() -> helper.assertTrue(npc.looks().equals("sad"), "did not stay sad"))
                .thenExecute(() -> {
                    npc.face.brief("happy", 0);
                    npc.face.over();
                    helper.assertTrue(npc.looks().equals("sad"), "the talk took it away");
                    MceServices.get().progress().world().restore(p.server, "gtwears");
                    helper.assertTrue(npc.looks().isEmpty(), "still sad in a new story");
                    helper.assertTrue(npc.getItemBySlot(EquipmentSlot.FEET).isEmpty(), "has them on in a new story");
                    npc.discard();
                })
                .thenSucceed();
    }

    /** Other clothes stay on through a save, only the story that put them on takes them off, and the usual ones come back. */
    @GameTest(template = "empty")
    public static void clothesChangeInAStory(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var clothes = MceServices.get().progress().clothes();
        String look = "'model':{'kind':'player','skin':'mce:textures/entity/player/wide/guard_m.png'}}";
        run(p, "dialogue gtwears:talk", "{'type':'dress'," + look);
        run(p, "dialogue gtwears:talk", "{'type':'dress','npc':'gtwears:one'," + look);
        helper.assertTrue(clothes.on(p.getUUID()).isPresent(), "the player wears what they wore");
        helper.assertTrue(clothes.of(p.getUUID(), "gtwears:one").isPresent(), "the character wears what they wore");
        var saved = MceServices.get().progress().save().getAsJsonObject("clothes");
        helper.assertTrue(saved.has(p.getStringUUID()), "the clothes are not saved");
        run(p, "dialogue gtwears:talk", "{'type':'dress','npc':'gtwears:one'}");
        helper.assertTrue(clothes.of(p.getUUID(), "gtwears:one").isEmpty(), "not as usual again");
        MceServices.get().progress().forget(p, "another");
        helper.assertTrue(clothes.on(p.getUUID()).isPresent(), "another story took the clothes");
        MceServices.get().progress().forget(p, "gtwears");
        helper.assertTrue(clothes.on(p.getUUID()).isEmpty(), "still dressed in a new story");
        helper.succeed();
    }
}
