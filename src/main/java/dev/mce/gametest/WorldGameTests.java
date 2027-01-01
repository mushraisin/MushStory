package dev.mce.gametest;

import dev.mce.data.load.FileKind;
import dev.mce.runtime.play.Worlds;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.stage.Stages;
import java.io.IOException;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What an author decides for a whole world: dying, the things, the void (D254). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class WorldGameTests {
    private WorldGameTests() {}

    private static Vec3 at(ServerPlayer p, String anchor) {
        return AnchorStore.get(p.server).find(anchor).map(a -> new Vec3(a.x(), a.y(), a.z())).orElseThrow();
    }

    private static ServerPlayer dies(ServerPlayer p) {
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
        ServerPlayer next = p.server.getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        next.connection.player = next; // as the game does it after the click
        return next;
    }

    @GameTest(template = "empty", batch = "worlds", timeoutTicks = 400)
    public static void dyingStaysInTheWorld(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtworld");
        ServerPlayer p = s.p();
        try {
            Stages.answer(p, "delete", "gt_pit");
            Stages.answer(p, "new", "EMPTY gt_pit Isle");
            s.is(p.level().dimension().location().getPath().startsWith("stage"), "not in the location");
            Vec3 isle = at(p, "gt_pit");

            // without any rules: back to where the location begins, things fall
            p.getInventory().setItem(3, new ItemStack(Items.BREAD, 5));
            p.moveTo(isle.x + 3, isle.y, isle.z);
            p = dies(p);
            s.is(p.position().distanceTo(isle) < 1.5, "came back at " + p.position() + " in " + p.level().dimension().location());
            s.is(p.getInventory().getItem(3).isEmpty(), "the bread was kept");

            s.save(FileKind.REALM, "isle", "{'name':'mce.story.NS.isle.text','anchor':'gt_pit','keeps':'all','abyss':'back','hurt':4,'fall':false,'builds':false}");
            p.getInventory().setItem(3, new ItemStack(Items.BREAD, 5));
            p.getInventory().setItem(20, new ItemStack(Items.STICK, 2));
            p.getInventory().armor.set(3, new ItemStack(Items.IRON_HELMET));
            p.experienceLevel = 7;
            p = dies(p);
            s.is(p.position().distanceTo(isle) < 1.5, "the second time at " + p.position());
            s.is(p.getInventory().getItem(3).getCount() == 5 && p.getInventory().getItem(20).getCount() == 2, "things are gone");
            s.is(p.getInventory().armor.get(3).is(Items.IRON_HELMET) && p.experienceLevel == 7, "the helmet or the experience is gone");

            s.save(FileKind.REALM, "isle", "{'name':'mce.story.NS.isle.text','anchor':'gt_pit','keeps':'worn','abyss':'back','hurt':4,'fall':false,'builds':false}");
            p.getInventory().setItem(20, new ItemStack(Items.STICK, 2));
            p = dies(p);
            s.is(p.getInventory().getItem(3).getCount() == 5 && p.getInventory().getItem(20).isEmpty(), "not only what is at hand");

            // the void gives them back
            p.invulnerableTime = 0;
            p.setHealth(20);
            for (int i = 0; i < 12; i++) {
                p.setOnGround(true);
                p.setOnGroundWithMovement(true, Vec3.ZERO);
                p.tickCount = i;
                Worlds.tick(p.server);
            }
            Vec3 stood = p.position();
            p.setOnGround(false);
            p.setPos(stood.x + 40, stood.y - 12, stood.z);
            p.fallDistance = 14;
            Worlds.tick(p.server);
            s.is(p.position().distanceTo(stood) < 1, "fell on, at " + p.position() + " from " + stood);
            s.is(p.getHealth() == 16, "it has cost " + (20 - p.getHealth()));
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().fall(), 6);
            s.is(p.getHealth() == 16, "hurt by a fall");
            var under = p.blockPosition().below();
            p.gameMode.destroyBlock(under);
            s.is(!p.level().getBlockState(under).isAir(), "the floor was broken");
            p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(20)).forEach(Entity::discard);
            Stages.answer(p, "delete", "gt_pit");
        } finally {
            new RemovalGameTests.Story(helper, "gtworld", p).end();
        }
        helper.succeed();
    }

    /** What the hero thinks comes up, is answered and is closed by the story (D255). */
    @GameTest(template = "empty", batch = "thoughts")
    public static void thoughtsAreClosedByTheStory(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtthink");
        var quests = dev.mce.MceServices.get().quests();
        var id = s.id("page");
        var me = s.p().getUUID();
        try {
            s.save(
                    FileKind.QUEST,
                    "page",
                    "{'title':'mce.story.NS.page.text','objectives':["
                            + "{'id':'a','kind':'think','text':'mce.story.NS.page.a','answer':'mce.story.NS.page.b'},"
                            + "{'id':'b','kind':'think','text':'mce.story.NS.page.c','when':{'fn':'objective_done','quest':'NS:page','objective':'a'},"
                            + "'until':{'op':'==','args':[{'fn':'quest_state','id':'NS:wood'},'completed']}}]}");
            quests.start(s.p(), id);
            s.is(quests.progress(me, id).count("a") == 1 && quests.progress(me, id).count("b") == 0, "the wrong thoughts are there");
            quests.advance(s.p(), id, java.util.Optional.empty());
            s.is(quests.progress(me, id).done("a"), "the first is not closed");
            for (int i = 0; i < 20 && quests.progress(me, id).count("b") == 0; i++) check(s);
            s.is(quests.progress(me, id).count("b") == 1 && quests.state(me, id).equals("active"), "the second has not come up");
            quests.complete(s.p(), id);
            s.is(quests.state(me, id).equals("completed") && !quests.progress(me, id).done("b"), "the story could not close it");
        } finally {
            s.end();
        }
        helper.succeed();
    }

    /** While somebody looks at their wounds the story waits for them (D256). */
    @SuppressWarnings("removal")
    @GameTest(template = "empty", batch = "pause", timeoutTicks = 200)
    public static void theStoryWaitsForAWindow(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        dev.mce.runtime.story.Actions.run(
                p,
                java.util.List.of(dev.mce.data.model.Action.CODEC
                        .parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(
                                "{'type':'later','ticks':10,'do':[{'type':'give','item':'minecraft:apple'}]}".replace('\'', '"')))
                        .getOrThrow()),
                "gtpause:test");
        dev.mce.runtime.story.StoryPause.says(p, true);
        helper.startSequence()
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 0, "the story went on");
                    helper.assertTrue(dev.mce.MceServices.get().npcs().busy(p.getUUID()), "fights do not wait");
                    dev.mce.runtime.story.StoryPause.says(p, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "it does not go on"))
                .thenExecute(() -> p.server.getPlayerList().remove(p))
                .thenSucceed();
    }

    /** What is asked from a window is heard, although the story waits for it: the player can sleep at a camp. */
    @SuppressWarnings("removal")
    @GameTest(template = "empty", batch = "pause", timeoutTicks = 600)
    public static void aWindowIsHeardInAPause(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        TestLand.under(p);
        long day = helper.getLevel().getDayTime();
        helper.getLevel().setDayTime(18000);
        dev.mce.runtime.story.Actions.run(
                p,
                java.util.List.of(dev.mce.data.model.Action.CODEC
                        .parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(
                                "{'type':'camp','slept':[{'type':'give','item':'minecraft:apple'}]}".replace('\'', '"')))
                        .getOrThrow()),
                "gtpause:camp");
        helper.onEachTick(() -> {
            if (helper.getTick() % 20 != 5) return;
            dev.mce.runtime.story.StoryPause.says(p, true);
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("sleep", 1);
            dev.mce.MceServices.get().progress().own("camp").onDone(p, o);
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "nobody has slept"))
                .thenExecute(() -> {
                    helper.getLevel().setDayTime(day);
                    p.server.getPlayerList().remove(p);
                })
                .thenSucceed();
    }

    private static void check(RemovalGameTests.Story s) {
        dev.mce.MceServices.get().quests().look(s.p());
    }
}
