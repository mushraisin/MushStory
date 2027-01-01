package dev.mce.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Grow;
import dev.mce.data.model.Reel;
import dev.mce.runtime.play.OwnPart;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D109: a memory in a skill makes the player stronger, survives a save and is given back when it is taken out. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GrowGameTests {
    private static final String STORY = "gtgrow:grow";

    private GrowGameTests() {}

    private static JsonObject put(String memory, String skill, int at) {
        JsonObject o = new JsonObject();
        o.addProperty("memory", memory);
        if (skill == null) return o;
        o.addProperty("skill", skill);
        o.addProperty("at", at);
        return o;
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void memoryInASkillGivesStrength(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        var progress = MceServices.get().progress();
        OwnPart<?> part = progress.own("growth");
        progress.own(p, Grow.Skills.usual(Grow.Where.PLACE), STORY);
        for (String kind : List.of("courage", "kindness"))
            progress.own(
                    p,
                    new Reel.Moment("gt.grow." + kind, Optional.empty(), 0, Optional.of(kind), Optional.empty()),
                    STORY);
        progress.own("growth").tick(p.server);
        float was = p.getMaxHealth();
        JsonObject open = new JsonObject();
        open.addProperty("name", "");
        open.addProperty("open", true);
        bowl(p);
        part.onDone(p, open);
        JsonObject heart = put("gt.grow.courage", "heart", 0);
        heart.addProperty("name", "");
        part.onDone(p, heart);
        helper.assertTrue(p.getMaxHealth() > was, "a memory in the heart gave nothing: " + p.getMaxHealth());
        float more = p.getMaxHealth();

        // a hand-made message with a place that does not exist, and a memory the player does not have
        JsonObject wrong = put("gt.grow.kindness", "heart", 99);
        wrong.addProperty("name", "");
        part.onDone(p, wrong);
        JsonObject strange = put("gt.grow.nothing", "heart", 1);
        strange.addProperty("name", "");
        part.onDone(p, strange);
        helper.assertTrue(p.getMaxHealth() == more, "health changed by a memory of another kind");

        JsonArray saved = part.save();
        helper.assertTrue(saved.toString().contains("gt.grow.courage"), "the skill is not saved: " + saved);
        JsonObject out = put("gt.grow.courage", null, 0);
        out.addProperty("name", "");
        part.onDone(p, out);
        helper.assertTrue(p.getMaxHealth() == was, "the memory was taken out, the strength stayed");
        progress.forget(p, "gtgrow");
        helper.succeed();
    }

    private static void memory(ServerPlayer p, String text, String kind) {
        MceServices.get()
                .progress()
                .own(p, new Reel.Moment(text, Optional.empty(), 0, Optional.of(kind), Optional.of(1)), STORY);
    }

    private static void into(ServerPlayer p, String text, int at) {
        JsonObject o = put(text, "one", at);
        o.addProperty("name", "");
        MceServices.get().progress().own("growth").onDone(p, o);
    }

    /** One skill: courage gives armor, courage with loss toughness; defeated pigs give a memory. */
    private static ServerPlayer grows(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var one = new Grow.Skill(
                "one",
                "gt.grow.one",
                Optional.empty(),
                2,
                List.of(
                        new Grow.Gift(Optional.of("courage"), Optional.empty(), "armor", 10),
                        new Grow.Gift(Optional.of("courage"), Optional.of("loss"), "knock", 100)),
                List.of(),
                Optional.empty(),
                Optional.empty());
        var pigs = new Deed("pigs", "gt.grow.pigs", "courage", Deed.Does.KILL, Optional.of("minecraft:pig"), 2);
        MceServices.get()
                .progress()
                .own(
                        p,
                        new Grow.Skills(
                                true,
                                "wing",
                                "facing",
                                Grow.Where.PLACE,
                                false,
                                true,
                                1,
                                false,
                                List.of(),
                                List.of(one),
                                List.of(pigs)),
                        STORY);
        JsonObject open = new JsonObject();
        open.addProperty("name", "");
        open.addProperty("open", true);
        bowl(p);
        MceServices.get().progress().own("growth").onDone(p, open);
        return p;
    }

    private static void near(GameTestHelper helper, double is, double wanted, String what) {
        helper.assertTrue(Math.abs(is - wanted) < 0.01, what + ": " + is + " instead of " + wanted);
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void twoMemoriesTogetherGiveMore(GameTestHelper helper) {
        ServerPlayer p = grows(helper);
        memory(p, "gt.grow.a", "courage");
        memory(p, "gt.grow.b", "loss");
        into(p, "gt.grow.a", 0);
        near(helper, p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, "one of the two was enough");
        into(p, "gt.grow.b", 1);
        near(helper, p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 1, "the two together");
        MceServices.get().progress().forget(p, "gtgrow");
        near(helper, p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, "after the story has been forgotten");
        helper.succeed();
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void memoryFadesWhileOnePlays(GameTestHelper helper) {
        ServerPlayer p = grows(helper);
        memory(p, "gt.grow.a", "courage");
        into(p, "gt.grow.a", 0);
        near(helper, p.getArmorValue(), 10, "a new memory");
        JsonObject shut = new JsonObject();
        shut.addProperty("name", "");
        shut.addProperty("closed", true);
        var part = MceServices.get().progress().own("growth");
        part.onDone(p, shut);
        double less = 10;
        for (int i = 0; i < 1300; i++) { // a minute of play
            if (i % 40 == 0) p.setYRot(i);
            part.tick(p.server);
            if (i == 800) less = p.getArmorValue();
        }
        near(helper, less, 7, "an old memory");
        near(helper, p.getArmorValue(), 0, "a memory that has faded");
        MceServices.get().progress().forget(p, "gtgrow");
        helper.succeed();
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void deedBecomesAMemory(GameTestHelper helper) {
        ServerPlayer p = grows(helper);
        var moments = MceServices.get().progress().own("moment");
        for (int i = 0; i < 2; i++) {
            helper.assertTrue(moments.of(p.getUUID(), "gt.grow.pigs") == null, "a memory too early");
            var pig = helper.spawn(EntityType.PIG, new BlockPos(1, 2, 1));
            pig.hurt(p.damageSources().playerAttack(p), 1000);
        }
        helper.assertTrue(moments.of(p.getUUID(), "gt.grow.pigs") != null, "two pigs gave no memory");
        MceServices.get().progress().forget(p, "gtgrow");
        helper.succeed();
    }

    /** Hearts over the usual ones are there again after the game was left, and other skills do not take them. */
    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void heartsOfASkillAreNotLost(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var part = MceServices.get().progress().own("growth");
        MceServices.get().progress().own(p, Grow.Skills.usual(Grow.Where.PLACE), STORY);
        memory(p, "gt.grow.a", "courage");
        part.tick(p.server);
        JsonObject open = new JsonObject();
        open.addProperty("name", "");
        open.addProperty("open", true);
        bowl(p);
        part.onDone(p, open);
        JsonObject heart = put("gt.grow.a", "heart", 0);
        heart.addProperty("name", "");
        part.onDone(p, heart);
        float most = p.getMaxHealth();
        helper.assertTrue(most > 20, "no more hearts: " + most);
        p.setHealth(most);
        part.tick(p.server);
        var kept = new com.google.gson.JsonArray();
        for (var one : part.save())
            if (one.getAsJsonObject()
                    .get("player")
                    .getAsString()
                    .equals(p.getUUID().toString())) kept.add(one);
        part.stop(p, "");
        helper.assertTrue(p.getHealth() == 20, "without the skill: " + p.getHealth()); // so the game finds them too
        part.load(kept);
        part.tick(p.server);
        helper.assertTrue(p.getHealth() == most, "health after the login: " + p.getHealth() + " of " + most);
        part.stop(p, "");
        helper.succeed();
    }

    /** The skills are changed only at one (D177): it is put there and clicked. */
    static void bowl(ServerPlayer p) {
        var at = p.blockPosition().east();
        p.level().setBlockAndUpdate(at, dev.mce.runtime.play.StillBowl.block().defaultBlockState());
        p.level()
                .getBlockState(at)
                .useWithoutItem(
                        p.level(),
                        p,
                        new net.minecraft.world.phys.BlockHitResult(
                                at.getCenter(), net.minecraft.core.Direction.UP, at, false));
    }
}
