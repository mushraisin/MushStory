package dev.mce.gametest;

import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Together;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** An NPC leads a player to a point and reports arrival (D12). */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NpcGameTests {
    private static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath("gt", "guide");

    private NpcGameTests() {}

    // not among others: who begins the story anew there sends this one back, too
    @GameTest(batch = "npc_leads", template = "lead", timeoutTicks = 2400)
    public static void npcLeadsAndArrives(GameTestHelper helper) {
        lead(helper);
    }

    /** A walled-off point is not crossed by a jump: the character keeps trying on its side. */
    @GameTest(template = "lead", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void npcDoesNotCrossAWall(GameTestHelper helper) {
        for (int y = 1; y <= 3; y++) for (int z = 0; z <= 3; z++) helper.setBlock(new BlockPos(3, y, z), Blocks.STONE);
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 2; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(start.x, start.y, start.z);
        NpcEntity npc = MceServices.get().npcs().spawn(helper.getLevel(), GUIDE, start, 0);
        boolean ok = MceServices.get()
                .npcs()
                .lead(player, GUIDE, List.of(new V3(3, 0, 0)), Optional.empty(), 1.0, 8, () -> {});
        helper.assertTrue(ok, "lead did not start (NPC not found near the player)");
        helper.onEachTick(() -> {
            helper.assertTrue(npc.getX() < start.x + 2.0, "went through the wall: " + npc.position());
            if (helper.getTick() == 150) {
                npc.discard();
                player.getServer().getPlayerList().remove(player);
                helper.succeed();
            }
        });
    }

    /** A patrol goes to its far point and turns back, without stopping a block short of it. */
    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void patrolGoesThereAndBack(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 2; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        NpcEntity npc = MceServices.get().npcs().spawn(helper.getLevel(), GUIDE, start, 0);
        var patrol = new dev.mce.data.model.NpcDef.Patrol(List.of(V3.ZERO, new V3(3, 0, 0)), true, 0.8, 5);
        AtomicBoolean there = new AtomicBoolean();
        helper.onEachTick(() -> {
            npc.motion().tickPatrol(patrol);
            double gone = npc.position().x - start.x;
            if (gone > 2.2) there.set(true);
            if (there.get() && gone < 1.2) {
                npc.discard();
                helper.succeed();
            }
        });
    }

    /** The author puts a character somewhere, moves it, puts one more and takes them away (D146). */
    @GameTest(template = "lead")
    public static void authorPutsACharacter(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        ResourceLocation who = ResourceLocation.fromNamespaceAndPath("gt", "put_by_author");
        Vec3 one = helper.absoluteVec(new Vec3(1.5, 1, 1.5)), two = helper.absoluteVec(new Vec3(4.5, 1, 1.5));
        p.moveTo(one);
        NpcPlaces.put(p, who, "move", at(one));
        NpcPlaces.put(p, who, "move", at(two)); // the same one, not a second
        helper.assertTrue(stands(p, who).equals(List.of(two)), "it is moved: " + stands(p, who));
        NpcPlaces.put(p, who, "more", at(one));
        helper.assertTrue(stands(p, who).size() == 2, "one more");
        NpcPlaces.put(p, who, "away", "");
        helper.assertTrue(stands(p, who).equals(List.of(two)), "the nearest one goes: " + stands(p, who));
        NpcPlaces.put(p, who, "away", "");
        helper.assertTrue(stands(p, who).isEmpty(), "nobody is left");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    /** The story knows who has died, and brings them back when it begins again (D182). */
    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void aDeathIsKnown(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        ResourceLocation who = ResourceLocation.fromNamespaceAndPath("gtdeath", "he");
        NpcPlaces.clear(p.server, who::equals); // the world is kept from one run to the next
        Vec3 home = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(home);
        NpcEntity npc = MceServices.get().npcs().spawn(helper.getLevel(), who, home, 0);
        helper.assertFalse(NpcPlaces.dead(p.server, who), "it is alive");
        npc.kill();
        npc.discard(); // its body is gone
        helper.assertTrue(NpcPlaces.dead(p.server, who), "nobody knows of it");
        var saved = NpcPlaces.get(p.server).save(new net.minecraft.nbt.CompoundTag(), p.registryAccess());
        helper.assertTrue(saved.toString().contains("gtdeath:he"), "not kept: " + saved);
        NpcPlaces.alive(p.server, "gtdeath");
        helper.succeedWhen(() -> {
            helper.assertTrue(stands(p, who).equals(List.of(home)), "does not come back: " + stands(p, who));
            helper.assertFalse(NpcPlaces.dead(p.server, who), "still dead");
            NpcPlaces.put(p, who, "away", "");
            p.server.getPlayerList().remove(p);
        });
    }

    private static String at(Vec3 v) {
        return v.x + " " + v.y + " " + v.z;
    }

    private static List<Vec3> stands(ServerPlayer p, ResourceLocation who) {
        List<Vec3> out = new java.util.ArrayList<>();
        NpcPlaces.list(p.server).forEach(e -> {
            var o = e.getAsJsonObject();
            if (o.get("id").getAsString().equals(who.toString()))
                out.add(new Vec3(
                        o.get("x").getAsDouble(),
                        o.get("y").getAsDouble(),
                        o.get("z").getAsDouble()));
        });
        return out;
    }

    /** One that flies crosses a gap in the floor and stays over the ground (D74). */
    @GameTest(template = "lead", timeoutTicks = 2400)
    public static void mothFliesOverAGap(GameTestHelper helper) {
        for (int z = 0; z <= 2; z++)
            for (int x : new int[] {0, 1, 2, 5, 6}) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        ResourceLocation moth = ResourceLocation.fromNamespaceAndPath("mce", "moth");
        NpcEntity npc = MceServices.get().npcs().spawn(helper.getLevel(), moth, start, 0);
        var patrol = new dev.mce.data.model.NpcDef.Patrol(List.of(V3.ZERO, new V3(4, 0, 0)), true, 0.8, 5);
        AtomicBoolean there = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (helper.getTick() < 40) return; // it rises first
            helper.assertTrue(
                    npc.getY() > start.y + 0.4, "too low: " + npc.position().subtract(start));
            npc.motion().tickPatrol(patrol);
            double gone = npc.position().x - start.x;
            if (gone > 3) there.set(true);
            if (there.get() && gone < 1.2) {
                npc.discard();
                helper.succeed();
            }
        });
    }

    // The template covers the whole floor: only the chunks of the template are ticked.
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    private static void lead(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 2; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(start.x, start.y, start.z);
        NpcEntity npc = MceServices.get().npcs().spawn(helper.getLevel(), GUIDE, start, 0);
        AtomicBoolean arrived = new AtomicBoolean();
        boolean ok = MceServices.get()
                .npcs()
                .lead(player, GUIDE, List.of(new V3(3, 0, 0)), Optional.empty(), 1.0, 8, () -> arrived.set(true));
        helper.assertTrue(ok, "lead did not start (NPC not found near the player)");
        helper.assertTrue(npc.motion().leading(), "NPC is not leading");
        helper.onEachTick(() -> {
            if (arrived.get()) {
                helper.assertTrue(npc.position().x >= start.x + 1.5, "arrived but did not move");
                npc.discard();
                player.getServer().getPlayerList().remove(player);
                helper.succeed();
            } else if (helper.getTick() == 190) {
                helper.fail("not arrived: moved " + npc.position().subtract(start) + ", leading "
                        + npc.motion().leading() + ", path "
                        + npc.getNavigation().getPath() + ", near "
                        + helper.getLevel()
                                .getEntities(npc, npc.getBoundingBox().inflate(1)));
            }
        });
    }

    /** Carried, then put down by crouching; a moment hands a thing over (D30). */
    @GameTest(template = "lead", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void carriesPutsDownAndReceives(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 2; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 start = helper.absoluteVec(new Vec3(3.5, 1, 1.5));
        player.moveTo(start.x, start.y, start.z);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("gt", "friend");
        NpcEntity npc = MceServices.get().npcs().spawn(helper.getLevel(), id, start.add(1.5, 0, 0), 0);
        var pairs = MceServices.get().npcs().pairs();
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(pairs.start(player, pair(id, Together.CARRY)), "nobody to carry");
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(pairs.is(player.getUUID(), Optional.of(id), Optional.of(Together.CARRY)), "not carried");
            helper.assertTrue(npc.getY() > player.getY() + 0.8, "not on the arms: " + npc.position());
            helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) < speed, "carrying is not slower");
            player.setPose(Pose.CROUCHING);
        });
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(npc.pair().isEmpty(), "still carried");
            helper.assertTrue(npc.getY() < player.getY() + 0.3, "left in the air: " + npc.position());
            helper.assertTrue(npc.home().distanceTo(npc.position()) < 1, "lives somewhere else");
            helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed, "still slow");
            player.setPose(Pose.STANDING);
            helper.assertTrue(pairs.start(player, pair(id, Together.GIVE)), "gives nothing");
        });
        helper.runAfterDelay(110, () -> {
            helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 2, "no bread");
            helper.assertTrue(npc.pair().isEmpty() && npc.getMainHandItem().isEmpty(), "the moment does not end");
            npc.discard();
            player.getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }

    private static Action.Pair pair(ResourceLocation npc, Together how) {
        return new Action.Pair(Optional.of(npc), how, Optional.of(ResourceLocation.parse("minecraft:bread")), 2, true);
    }
}
