package dev.mce.client.sound;

import dev.mce.client.config.ClientConfig;
import java.util.function.Consumer;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** The sliders for the music of stories (D188) and the letters of lines (D216) among those of the game, where everybody looks for it. */
public final class MusicSlider {
    private MusicSlider() {}

    public static void onInit(ScreenEvent.Init.Post e, ClientConfig config) {
        if (!(e.getScreen() instanceof SoundOptionsScreen)) return;
        for (var part : e.getListenersList()) 
            if (part instanceof OptionsList list) {
                list.addBig(option("mce.config.storyMusic", config.storyMusic(), v -> {
                    config.storyMusic(v);
                    ClientMusic.slid();
                }));
                list.addBig(option("mce.config.letterSounds", config.letterSounds(), config::letterSounds));
            }
    }

    private static OptionInstance<Double> option(String name, double now, Consumer<Double> does) {
        return new OptionInstance<>(
                name,
                OptionInstance.cachedConstantTooltip(Component.translatable(name + ".tooltip")),
                (words, v) -> v <= 0
                        ? Options.genericValueLabel(words, CommonComponents.OPTION_OFF)
                        : Component.translatable("options.percent_value", words, (int) (v * 100)),
                OptionInstance.UnitDouble.INSTANCE,
                now,
                does);
    }
}
