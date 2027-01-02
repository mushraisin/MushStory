package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Builds;
import dev.mce.runtime.terrain.Rifts;
import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The land moves (D280): waves, rifts, buildings that come and go. */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class TerrainGameTests {
    private TerrainGameTests() {}

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper h, String story) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        MceServices.get().progress().world().restore(p.server, story); // one that failed before has left the land as it was
        Vec3 at = h.absoluteVec(new Vec3(0.5, 4, 0.5)); // places without an anchor are counted from here
        p.moveTo(at.x, at.y, at.z);
        return p;
    }

    private static void run(ServerPlayer p, String story, String json) {
        Action a = Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        Actions.run(p, List.of(a), story + ":test");
    }

    private static void over(GameTestHelper h, ServerPlayer p, String story) {
        MceServices.get().progress().world().restore(p.server, story);
        p.server.getPlayerList().remove(p);
    }

    private static void ground(GameTestHelper h) {
        for (int x = 0; x <= 7; x++)
            for (int z = 0; z <= 7; z++) for (int y = 1; y <= 3; y++) h.setBlock(x, y, z, y == 3 ? Blocks.GRASS_BLOCK : Blocks.DIRT);
    }

    /** What nobody built becomes other ground; planks stay, and a story begun anew has its grass back. */
    @GameTest(template = "empty", batch = "land_wave", timeoutTicks = 300)
    public static void waveLeavesBuildings(GameTestHelper h) {
        ServerPlayer p = player(h, "waves");
        ground(h);
        h.setBlock(4, 3, 4, Blocks.OAK_PLANKS);
        run(p, "waves", "{'type':'land_wave','at':[3,0,3],'radius':5,'speed':10,'block':'minecraft:sand','then':[{'type':'give','item':'minecraft:apple'}]}");
        h.runAfterDelay(120, () -> {
            h.assertBlockPresent(Blocks.SAND, 3, 3, 3);
            h.assertBlockPresent(Blocks.SAND, 5, 3, 4);
            h.assertBlockPresent(Blocks.OAK_PLANKS, 4, 3, 4);
            h.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "nothing has followed");
            over(h, p, "waves");
            h.assertBlockPresent(Blocks.GRASS_BLOCK, 3, 3, 3);
            h.succeed();
        });
    }

    /** It opens, closes by itself, and a chest that fell in comes back with what was in it. */
    @GameTest(template = "empty", batch = "land_rift", timeoutTicks = 400)
    public static void riftGivesBackWhatItTook(GameTestHelper h) {
        ServerPlayer p = player(h, "rifts");
        ground(h);
        h.setBlock(4, 4, 4, Blocks.CHEST);
        ((ChestBlockEntity) h.getBlockEntity(new BlockPos(4, 4, 4))).setItem(3, new ItemStack(Items.DIAMOND, 7));
        run(p, "rifts", "{'type':'rift','name':'one','points':[[0,0,4],[7,0,4]],'width':4,'depth':3,'seconds':1,'open':2}");
        h.runAfterDelay(35, () -> {
            h.assertTrue(Rifts.open(p.server, "rifts", "one") > 10, "not open");
            h.assertBlockPresent(Blocks.AIR, 4, 4, 4);
            h.assertBlockPresent(Blocks.AIR, 4, 3, 4);
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(Rifts.open(p.server, "rifts", "one") == 0, "not closed");
            h.assertBlockPresent(Blocks.GRASS_BLOCK, 4, 3, 4);
            ItemStack in = ((ChestBlockEntity) h.getBlockEntity(new BlockPos(4, 4, 4))).getItem(3);
            h.assertTrue(in.is(Items.DIAMOND) && in.getCount() == 7, "in the chest is " + in);
            h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, h.getBounds().inflate(3)).isEmpty(), "something fell out");
            over(h, p, "rifts");
            h.succeed();
        });
    }

    /** Somebody who falls in is told of it once. */
    @GameTest(template = "empty", batch = "land_fall", timeoutTicks = 300)
    public static void fallingInIsNoticed(GameTestHelper h) {
        ServerPlayer p = player(h, "falls");
        for (int x = 0; x <= 7; x++) for (int z = 0; z <= 7; z++) for (int y = 1; y <= 7; y++) h.setBlock(x, y, z, Blocks.DIRT);
        run(p, "falls", "{'type':'rift','points':[[0,4,4],[7,4,4]],'width':4,'depth':6,'seconds':0.5,'fell':[{'type':'give','item':'minecraft:apple'}]}");
        h.runAfterDelay(40, () -> {
            Vec3 in = h.absoluteVec(new Vec3(4.5, 4, 4.5));
            p.moveTo(in.x, in.y, in.z);
        });
        h.runAfterDelay(80, () -> {
            h.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "apples: " + p.getInventory().countItem(Items.APPLE));
            over(h, p, "falls");
            h.assertBlockPresent(Blocks.DIRT, 4, 5, 4);
            h.succeed();
        });
    }

    /** A saved building goes, and comes back with the same blocks; what somebody else put there is not taken. */
    @GameTest(template = "empty", batch = "land_build", timeoutTicks = 300)
    public static void buildingGoesAndComes(GameTestHelper h) throws IOException {
        ServerPlayer p = player(h, "houses");
        for (int y = 1; y <= 4; y++) h.setBlock(3, y, 3, Blocks.OAK_PLANKS);
        ResourceLocation id = ResourceLocation.parse("houses:" + Builds.DIR + "pole" + Builds.END);
        Builds.save(h.getLevel(), id, h.absolutePos(new BlockPos(3, 1, 3)), h.absolutePos(new BlockPos(3, 4, 3)), new AnchorStore.Anchor(h.getLevel().dimension(), p.getX(), p.getY(), p.getZ(), 0));
        h.setBlock(3, 2, 3, Blocks.STONE);
        run(p, "houses", "{'type':'build','build':'" + id + "','gone':true,'how':'fall','seconds':1}");
        h.runAfterDelay(70, () -> {
            h.assertBlockPresent(Blocks.AIR, 3, 1, 3);
            h.assertBlockPresent(Blocks.STONE, 3, 2, 3);
            h.assertBlockPresent(Blocks.AIR, 3, 4, 3);
            run(p, "houses", "{'type':'build','build':'" + id + "','how':'sweep','seconds':1}");
        });
        h.runAfterDelay(160, () -> {
            for (int y = 1; y <= 4; y++) h.assertBlockPresent(Blocks.OAK_PLANKS, 3, y, 3);
            over(h, p, "houses");
            h.succeed();
        });
    }
}
