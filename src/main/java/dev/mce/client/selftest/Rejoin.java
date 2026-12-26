package dev.mce.client.selftest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.level.storage.LevelResource;

/** Leaves the server or the own world and comes again; the script goes on once the player is back. */
final class Rejoin {
    private Rejoin() {}

    static void now(Minecraft mc) {
        ServerData server = mc.getCurrentServer();
        var own = mc.getSingleplayerServer();
        mc.level.disconnect();
        mc.disconnect();
        if (own == null) {
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(server.ip), server, false, null);
            return;
        }
        String world = own.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString();
        mc.createWorldOpenFlows().openWorld(world, () -> mc.setScreen(new TitleScreen()));
    }
}
