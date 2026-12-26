package dev.mce.client.config;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

/** Where short NPC lines (barks) appear for this player. */
public enum NpcSpeech implements TranslatableEnum {
    OVERHEAD,
    HOTBAR,
    OFF;

    @Override
    public Component getTranslatedName() {
        return Component.translatable("mce.config.npcSpeech." + name().toLowerCase(Locale.ROOT));
    }
}
