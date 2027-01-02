package dev.mce.gametest;

import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.save.Beginning;
import dev.mce.runtime.save.Played;
import dev.mce.runtime.save.PlayedWatch;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A game that its author has played begins as it was meant (D290). All of them put the whole world back, so each is alone. */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class BeginningGameTests {
    private static final ResourceLocation WHO = ResourceLocation.fromNamespaceAndPath("gtbegin", "anna");

    private BeginningGameTests() {}

    private static ServerPlayer player(GameTestHelper h, GameType mode) {
        ServerPlayer p = PowerGameTests.player(h, "gtbegin");
        Beginning.keep(p.server);
        Beginning.get(p.server).hands(true);
        p.setGameMode(mode);
        PlayedWatch.look(p.server);
        return p;
    }

    private static void over(GameTestHelper h, ServerPlayer p) {
        Beginning.keep(p.server);
        PowerGameTests.over(h, p, "gtbegin");
    }

    private static void click(ServerPlayer p, BlockPos at) {
        p.gameMode.useItemOn(p, p.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(at.getCenter(), Direction.UP, at, false));
    }

    private static void door(GameTestHelper h, BlockPos at) {
        h.setBlock(at, Blocks.OAK_DOOR.defaultBlockState());
        h.getLevel().setBlock(h.absolutePos(at.above()), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    @GameTest(template = "empty", batch = "begin_blocks", timeoutTicks = 200)
    public static void whatIsPlayedGoesBack(GameTestHelper h) {
        BlockPos door = new BlockPos(3, 2, 3), chest = new BlockPos(5, 2, 3), wall = new BlockPos(3, 2, 5), air = new BlockPos(5, 2, 5);
        door(h, door);
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(wall, Blocks.OAK_LOG);
        ((ChestBlockEntity) h.getBlockEntity(chest)).setItem(3, new ItemStack(Items.APPLE, 5));
        ServerPlayer p = player(h, GameType.SURVIVAL);
        Vec3 in = h.absoluteVec(new Vec3(4, 2, 4));
        p.moveTo(in.x, in.y, in.z);
        click(p, h.absolutePos(door));
        h.assertTrue(h.getBlockState(door).getValue(DoorBlock.OPEN), "the door has not opened");
        click(p, h.absolutePos(chest));
        p.closeContainer();
        ((ChestBlockEntity) h.getBlockEntity(chest)).clearContent();
        p.gameMode.destroyBlock(h.absolutePos(wall));
        h.assertBlockPresent(Blocks.AIR, wall);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
        BlockPos floor = h.absolutePos(air.below());
        p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(floor.getCenter(), Direction.UP, floor, false));
        h.assertBlockPresent(Blocks.DIRT, air);
        Beginning.Changes c = Beginning.changes(p.server);
        h.assertTrue(c.byHand() == 2 && c.blocks() == 3, "remembered by hand " + c.byHand() + " and else " + c.blocks());
        Beginning.anew(p.server);
        h.assertTrue(!h.getBlockState(door).getValue(DoorBlock.OPEN) && !h.getBlockState(door.above()).getValue(DoorBlock.OPEN), "the door is open");
        h.assertTrue(((ChestBlockEntity) h.getBlockEntity(chest)).getItem(3).getCount() == 5, "the chest is empty");
        h.assertBlockPresent(Blocks.OAK_LOG, wall);
        h.assertBlockPresent(Blocks.AIR, air);
        h.assertTrue(Beginning.changes(p.server).none(), "something is left: " + Beginning.changes(p.server));
        over(h, p);
    }

    /** Somebody put there after a new game has begun, by a command or with a building, is nobody of an earlier time. */
    @GameTest(template = "empty", batch = "begin_later", timeoutTicks = 200)
    public static void whoeverComesLaterStays(GameTestHelper h) {
        ServerPlayer p = player(h, GameType.SURVIVAL);
        Beginning.anew(p.server);
        var one = new dev.mce.runtime.npc.NpcEntity(MceServices.get().npcs().types().npc(), h.getLevel());
        one.setNpcId(WHO);
        Vec3 at = h.absoluteVec(new Vec3(4, 2, 4));
        one.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(one), "was not let in");
        h.runAfterDelay(20, () -> {
            h.assertTrue(one.tickCount > 5 && !one.isRemoved(), "another one has taken its place");
            one.discard();
            over(h, p);
        });
    }

    /** What an author builds stays, also where they have played before. */
    @GameTest(template = "empty", batch = "begin_built", timeoutTicks = 200)
    public static void whatIsBuiltStays(GameTestHelper h) {
        BlockPos wall = new BlockPos(3, 2, 5), other = new BlockPos(5, 2, 5);
        h.setBlock(wall, Blocks.OAK_LOG);
        h.setBlock(other, Blocks.OAK_LOG);
        ServerPlayer p = player(h, GameType.SURVIVAL);
        p.gameMode.destroyBlock(h.absolutePos(wall));
        p.setGameMode(GameType.CREATIVE);
        PlayedWatch.look(p.server);
        p.gameMode.destroyBlock(h.absolutePos(other));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BRICKS));
        BlockPos floor = h.absolutePos(wall.below());
        p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(floor.getCenter(), Direction.UP, floor, false));
        h.assertBlockPresent(Blocks.BRICKS, wall);
        Beginning.anew(p.server);
        h.assertBlockPresent(Blocks.BRICKS, wall);
        h.assertBlockPresent(Blocks.AIR, other);
        over(h, p);
    }

    /** A story opens, a player closes, or the other way round: the first state counts. */
    @GameTest(template = "empty", batch = "begin_both", timeoutTicks = 200)
    public static void storyAndPlayerInTurn(GameTestHelper h) {
        BlockPos one = new BlockPos(3, 2, 5), two = new BlockPos(5, 2, 5);
        h.setBlock(one, Blocks.OAK_LOG);
        h.setBlock(two, Blocks.OAK_LOG);
        ServerPlayer p = player(h, GameType.SURVIVAL);
        ServerLevel level = h.getLevel();
        var world = MceServices.get().progress().world();
        world.change(level, h.absolutePos(one), "gtbegin:test", () -> h.setBlock(one, Blocks.STONE));
        p.gameMode.destroyBlock(h.absolutePos(one));
        world.change(level, h.absolutePos(one), "gtbegin:test", () -> h.setBlock(one, Blocks.GOLD_BLOCK));
        p.gameMode.destroyBlock(h.absolutePos(two));
        world.change(level, h.absolutePos(two), "gtbegin:test", () -> h.setBlock(two, Blocks.GOLD_BLOCK));
        Beginning.anew(p.server);
        h.assertBlockPresent(Blocks.OAK_LOG, one);
        h.assertBlockPresent(Blocks.OAK_LOG, two);
        over(h, p);
    }

    @GameTest(template = "empty", batch = "begin_people", timeoutTicks = 400)
    public static void charactersStandWhereTheyWerePut(GameTestHelper h) {
        ServerPlayer p = player(h, GameType.SURVIVAL);
        Vec3 first = h.absoluteVec(new Vec3(2.5, 2, 6.5)), then = h.absoluteVec(new Vec3(6.5, 2, 2.5));
        var npcs = MceServices.get().npcs();
        NpcEntity npc = npcs.spawn(h.getLevel(), WHO, first, 90);
        npc.moveTo(then.x, then.y, then.z, 0, 0);
        npc.setHome(then); // as a talk leaves it
        NpcEntity made = npcs.spawn(h.getLevel(), WHO, then, 0);
        MceServices.get().progress().world().lies(made, "gtbegin:test");
        h.runAfterDelay(5, () -> Beginning.anew(p.server));
        h.runAfterDelay(20, () -> {
            List<NpcEntity> there = all(h);
            h.assertTrue(there.size() == 1, there.size() + " stand there");
            NpcEntity now = there.getFirst();
            h.assertTrue(now.position().distanceTo(first) < 0.1, "it stands at " + now.position().subtract(first));
            h.assertTrue(Math.abs(now.getYRot() - 90) < 1, "it looks to " + now.getYRot());
            now.hurt(now.damageSources().genericKill(), 1000);
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(all(h).isEmpty() && NpcPlaces.dead(p.server, WHO), "it lives");
            Beginning.anew(p.server);
        });
        h.runAfterDelay(80, () -> {
            h.assertTrue(all(h).size() == 1 && all(h).getFirst().position().distanceTo(first) < 0.1, "it has not come back");
            all(h).forEach(NpcEntity::discard);
            over(h, p);
        });
    }

    private static List<NpcEntity> all(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(NpcEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(20), n -> n.isAlive() && n.npcId().filter(WHO::equals).isPresent());
    }

    @GameTest(template = "empty", batch = "begin_beings", timeoutTicks = 400)
    public static void theKilledLiveAndNothingLiesAround(GameTestHelper h) {
        ServerPlayer p = player(h, GameType.CREATIVE); // who builds it
        Vec3 in = h.absoluteVec(new Vec3(4, 2, 4));
        p.moveTo(in.x, in.y, in.z);
        Pig pig = h.spawn(EntityType.PIG, 4, 2, 6);
        var stand = h.spawn(EntityType.ARMOR_STAND, 6, 2, 6);
        p.setGameMode(GameType.SURVIVAL);
        h.runAfterDelay(10, () -> {
            PlayedWatch.look(p.server);
            pig.hurt(pig.damageSources().playerAttack(p), 1000);
            p.attack(stand);
            p.attack(stand);
            p.attack(stand);
            p.drop(new ItemStack(Items.APPLE), false);
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(near(h, Pig.class) == 0, "the pig lives");
            h.assertTrue(near(h, ItemEntity.class) > 0, "nothing lies there");
            Beginning.anew(p.server);
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(near(h, Pig.class) == 1, near(h, Pig.class) + " pigs");
            h.assertTrue(near(h, net.minecraft.world.entity.decoration.ArmorStand.class) == 1, "the stand is not there");
            h.assertTrue(near(h, ItemEntity.class) == 0, "things lie around");
            over(h, p);
        });
    }

    private static int near(GameTestHelper h, Class<? extends net.minecraft.world.entity.Entity> what) {
        return h.getLevel().getEntitiesOfClass(what, new AABB(h.absolutePos(new BlockPos(4, 2, 4))).inflate(6), e -> e.isAlive()).size();
    }

    /** How far the stories were is forgotten, and the file holds what has been played. */
    @GameTest(template = "empty", batch = "begin_story", timeoutTicks = 200)
    public static void storiesBeginFromZero(GameTestHelper h) {
        ServerPlayer p = player(h, GameType.SURVIVAL);
        BlockPos wall = new BlockPos(3, 2, 5);
        h.setBlock(wall, Blocks.OAK_LOG);
        p.gameMode.destroyBlock(h.absolutePos(wall));
        var mce = MceServices.get();
        mce.npcs().acquaintances().reveal(p.getUUID(), WHO);
        var tag = Played.get(p.server).save(new net.minecraft.nbt.CompoundTag(), p.registryAccess());
        h.assertTrue(tag.getCompound("blocks").getCompound("minecraft:overworld").getLongArray("at").length == 1, "not saved: " + tag);
        Beginning.anew(p.server);
        h.assertTrue(!mce.npcs().acquaintances().knows(p.getUUID(), WHO), "they know each other");
        h.assertTrue(p.server.overworld().getDayTime() == 0, "it is not the morning");
        over(h, p);
    }
}
