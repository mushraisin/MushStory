package dev.mce.client.play;

import dev.mce.client.ui.Aside;
import dev.mce.runtime.net.PlayPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.network.PacketDistributor;

/** Tells the server that the player looks into a window of their own, so that the story waits (D256). */
public final class OwnWindow {
    /** So often it is said again. */
    private static final int AGAIN = 20;

    private boolean told;
    private int age;

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            told = false;
            return;
        }
        boolean now = mine(mc.screen);
        if (now == told && (!now || ++age < AGAIN)) return;
        told = now;
        age = 0;
        PacketDistributor.sendToServer(new PlayPayloads.Done("pause", "{\"on\":" + now + "}"));
    }

    /** One that the player has opened by themselves; those of the story, a camp too, of the editor and the chat are not meant. */
    static boolean mine(Screen s) {
        if (s == null || s instanceof ChatScreen || s instanceof DeathScreen || s instanceof CampScreen) return false;
        return s instanceof Aside || !s.getClass().getName().startsWith("dev.mce.");
    }
}
