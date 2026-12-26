package dev.mce.core;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;

/** Immutable facts about the running environment, captured once at mod construction. */
public record MceInfo(String modVersion, String neoForgeVersion, String minecraftVersion, Dist dist) {

    public static MceInfo detect(ModContainer self, Dist dist) {
        return new MceInfo(
                self.getModInfo().getVersion().toString(), versionOf("neoforge"), versionOf("minecraft"), dist);
    }

    private static String versionOf(String modId) {
        return ModList.get()
                .getModContainerById(modId)
                .map(c -> c.getModInfo().getVersion().toString())
                .orElse("unknown");
    }
}
