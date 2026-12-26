package dev.mce.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import dev.mce.MceMod;
import dev.mce.MceServices;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Server-side smoke tests. Registered only when the "mce" GameTest namespace is enabled
 * (dev runs and CI), so they never run in a player's game.
 */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CoreGameTests {
    private CoreGameTests() {}

    @GameTest(template = "empty")
    public static void commandTreeIsRegistered(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        CommandDispatcher<CommandSourceStack> dispatcher = server.getCommands().getDispatcher();
        CommandNode<CommandSourceStack> root = dispatcher.getRoot().getChild("mce");
        helper.assertTrue(root != null, "/mce is not registered");
        helper.assertTrue(root.getChild("version") != null, "/mce version is missing");
        helper.assertTrue(root.getChild("status") != null, "/mce status is missing");
        try {
            int result = dispatcher.execute("mce version", server.createCommandSourceStack());
            helper.assertTrue(result == 1, "/mce version returned " + result);
        } catch (CommandSyntaxException e) {
            helper.fail("/mce version failed: " + e.getMessage());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void validateRunsOnAnEmptyWorld(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        try {
            int result =
                    server.getCommands().getDispatcher().execute("mce validate", server.createCommandSourceStack());
            helper.assertTrue(result == 1, "/mce validate reported errors on an empty world");
        } catch (CommandSyntaxException e) {
            helper.fail("/mce validate failed: " + e.getMessage());
        }
        helper.assertTrue(!MceServices.get().stories().current().report().hasErrors(), "registry has errors");
        helper.succeed();
    }
}
