package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.Action;
import dev.mce.data.model.Deed;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.net.CarryPayloads;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.play.HappeningRun;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D277, D278: a large event goes from stage to stage for all its players, and things of a live scene can be struck. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class HappeningGameTests {
    private HappeningGameTests() {}

    private static ServerPlayer player(GameTestHelper helper, double x) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.CREATIVE);
        Vec3 at = helper.absoluteVec(new Vec3(x, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, -90, 0);
        return p;
    }

    /** Won is glowing, lost is luck; players of the tests beside come to one that lets them join, so it has its own. */
    private static Action event(String name, boolean joins, String stages) {
        String potion = "[{'type':'potion','potion':'minecraft:%s','seconds':30}]";
        String json = "{'type':'happening','name':'" + name + "','at':[0,0,0],'reach':8,'joins':" + joins + ",'stages':" + stages
                + ",'then':" + potion.formatted(joins ? "invisibility" : "glowing") + ",'lost':" + potion.formatted("luck") + "}";
        return Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json.replace('\'', '"'))).getOrThrow();
    }

    private static void over(ServerPlayer... all) {
        for (ServerPlayer p : all) p.server.getPlayerList().remove(p);
    }

    private static void target(ServerPlayer p, String name) {
        MceServices.get().triggers().did(p, Deed.Does.TARGET, name);
    }

    /** What one does counts for both; the one who comes later is in it too. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void allCountTogether(GameTestHelper helper) {
        ServerPlayer a = player(helper, 1.5), b = player(helper, 1.5);
        Actions.run(a, List.of(event("gt_both", true, "[{'goal':{'does':'target','of':'eye','count':4,'grows':false}}]")), "gtevent:both");
        helper.runAfterDelay(60, () -> {
            target(a, "eye");
            target(b, "eye_2");
            target(b, "tail"); // another thing
            helper.assertFalse(a.hasEffect(MobEffects.INVISIBILITY), "over too soon");
            target(a, "eye_3");
            target(b, "eye");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(a.hasEffect(MobEffects.INVISIBILITY) && b.hasEffect(MobEffects.INVISIBILITY), "not over for both yet");
            over(a, b);
        });
    }

    /** A stage that was not done in its time begins again, and the last one is lost. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void lateIsAgainOrLost(GameTestHelper helper) {
        ServerPlayer p = player(helper, 1.5);
        String goal = "'goal':{'does':'signal','of':'gt_bell','count':1},'seconds':2";
        Actions.run(p, List.of(event("gt_late", false, "[{" + goal + ",'late':'again'},{" + goal + ",'late':'lost'}]")), "gtevent:late");
        helper.runAfterDelay(65, () -> { // the first has begun again
            helper.assertFalse(p.hasEffect(MobEffects.LUCK), "lost too soon");
            MceServices.get().triggers().did(p, Deed.Does.SIGNAL, "gt_bell");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(p.hasEffect(MobEffects.LUCK), "not lost yet");
            helper.assertTrue(helper.getTick() > 90, "the second stage had no time");
            helper.assertFalse(p.hasEffect(MobEffects.GLOWING), "lost is not won");
            over(p);
        });
    }

    /** Whoever leads it goes on by a command. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void canBeLed(GameTestHelper helper) {
        ServerPlayer p = player(helper, 1.5);
        String goal = "{'goal':{'does':'signal','of':'gt_never','count':1}}";
        Actions.run(p, List.of(event("gt_led", false, "[" + goal + "," + goal + "]")), "gtevent:led");
        helper.runAfterDelay(20, () -> helper.assertTrue(HappeningRun.go(p, 1), "nothing goes on"));
        helper.runAfterDelay(30, () -> helper.assertFalse(p.hasEffect(MobEffects.GLOWING), "one stage is left"));
        helper.runAfterDelay(40, () -> HappeningRun.go(p, 1));
        helper.succeedWhen(() -> {
            helper.assertTrue(p.hasEffect(MobEffects.GLOWING), "not over yet");
            over(p);
        });
    }

    /** Two blows by hand, not at once and not from afar; an arrow breaks the other one. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void thingsCanBeStruck(GameTestHelper helper) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("gt", "storm");
        StoryRegistry registry = SceneGameTests.registry("""
            { "schemaVersion": 1, "mode": "live", "duration": 400, "props": [
              { "id": "near", "block": "minecraft:stone", "target": { "hits": 2 } },
              { "id": "far", "block": "minecraft:stone", "target": { "hits": 1, "wide": 0.7 } } ],
              "tracks": [
                { "type": "prop", "target": "near", "keys": [ { "t": 0, "pos": [2, 1, 0] } ] },
                { "type": "prop", "target": "far", "keys": [ { "t": 0, "pos": [1, 12, 0] } ] } ] }
            """);
        VariableStore variables = new VariableStore(() -> registry);
        Acquaintances known = new Acquaintances();
        SceneDirector director = new SceneDirector(() -> registry, variables, known);
        director.connect(new DialogueService(() -> registry, variables, known));
        ServerPlayer p = player(helper, 1.5);
        director.start(id, p, List.of(p));
        director.tick(p.server);
        int scene = director.running().findFirst().orElseThrow().id();
        var near = new CarryPayloads.Struck(scene, "near", 0, true);
        director.strikes(p, near);
        director.strikes(p, near); // in the same tick
        helper.assertTrue(director.struck(id).get("near") == 1, "one blow, not two at once");
        director.strikes(p, new CarryPayloads.Struck(scene, "far", 0, true));
        helper.assertFalse(director.struck(id).containsKey("far"), "nobody reaches so far");
        Vec3 from = p.position().add(-1, 12.5, 0);
        Arrow arrow = new Arrow(helper.getLevel(), from.x, from.y, from.z, new ItemStack(Items.ARROW), null);
        arrow.setDeltaMovement(3, 0, 0);
        helper.getLevel().addFreshEntity(arrow);
        helper.onEachTick(() -> director.tick(p.server));
        helper.runAfterDelay(10, () -> director.strikes(p, near));
        helper.succeedWhen(() -> {
            var left = director.struck(id);
            helper.assertTrue(left.getOrDefault("near", 9) == 0, "the near one still stands");
            helper.assertTrue(left.getOrDefault("far", 9) == 0, "the arrow has missed");
            helper.assertTrue(arrow.isRemoved(), "the arrow flies on");
            director.stopAll(x -> true);
            over(p);
        });
    }
}
