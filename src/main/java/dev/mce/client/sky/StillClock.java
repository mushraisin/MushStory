package dev.mce.client.sky;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameRules;

/** The hour of a location stands still (D214); else the sun would jump back at every word of the server. */
public final class StillClock {
    private StillClock() {}

    public static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().getPath().startsWith("stage")) return;
        if (!level.dimension().location().getNamespace().equals("mce")) return;
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, null);
    }
}
