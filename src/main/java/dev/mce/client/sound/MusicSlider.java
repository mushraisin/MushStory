package dev.mce.client.sound;

import dev.mce.client.config.ClientConfig;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** The slider for the music of stories among those of the game (D188), where everybody looks for it. */
public final class MusicSlider {
    private static final String NAME = "mce.config.storyMusic";

    private MusicSlider() {}

    public static void onInit(ScreenEvent.Init.Post e, ClientConfig config) {
        if (!(e.getScreen() instanceof SoundOptionsScreen)) return;
        for (var part : e.getListenersList()) if (part instanceof OptionsList list) list.addBig(option(config));
    }

    private static OptionInstance<Double> option(ClientConfig config) {
        return new OptionInstance<>(
                NAME,
                OptionInstance.cachedConstantTooltip(Component.translatable(NAME + ".tooltip")),
                (words, v) -> v <= 0
                        ? Options.genericValueLabel(words, CommonComponents.OPTION_OFF)
                        : Component.translatable("options.percent_value", words, (int) (v * 100)),
                OptionInstance.UnitDouble.INSTANCE,
                config.storyMusic(),
                v -> {
                    config.storyMusic(v);
                    ClientMusic.slid();
                });
    }
}
