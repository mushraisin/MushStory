package dev.mce.client.menu;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.runtime.save.TrialWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.slf4j.LoggerFactory;

/** An author plays their own game like somebody who has just got it, and comes back to a world nobody has touched (D290). */
public final class Trial {
    private static final String END = " trial";

    private Trial() {}

    public static void listen(IEventBus bus) {
        bus.addListener((ScreenEvent.Init.Post e) -> {
            if (!(e.getScreen() instanceof PauseScreen s) || !s.showsPauseMenu() || !here()) return;
            UiButton b = new UiButton(Component.translatable("mce.trial.end"), s.width / 2 - 102, 4, 204, 18, Trial::end).icon(Icon.BACK);
            e.addListener(b);
        });
        bus.addListener((ScreenEvent.Render.Post e) -> {
            if (e.getScreen() instanceof PauseScreen s && s.showsPauseMenu() && here())
                e.getGuiGraphics().drawCenteredString(Minecraft.getInstance().font, Component.translatable("mce.trial.what"), s.width / 2, 26, Ui.soft());
        });
    }

    private static Path world() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        return server == null ? null : server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
    }

    /** Whether the world that is open now is a trial. */
    public static boolean here() {
        Path w = world();
        return w != null && TrialWorld.of(w).isPresent();
    }

    public static boolean is(Path world) {
        return Files.isRegularFile(world.resolve("mce").resolve(TrialWorld.FILE));
    }

    /** @param mode how the players of the game begin, or null for that of the world */
    public static void begin(GameType mode) {
        Minecraft mc = Minecraft.getInstance();
        Path now = world();
        if (now == null) return;
        Path real = TrialWorld.of(now).orElse(now), to = real.resolveSibling(real.getFileName() + END);
        leave(mc);
        CompletableFuture.supplyAsync(
                        () -> {
                            try {
                                copy(real, to, mode);
                                return to.getFileName().toString();
                            } catch (IOException e) {
                                LoggerFactory.getLogger("MCE/Look").error("No trial", e);
                                return real.getFileName().toString(); // back to where they were
                            }
                        },
                        Util.ioPool())
                .thenAcceptAsync(id -> Worlds.open(id, () -> mc.setScreen(new TitleScreen())), mc);
    }

    private static void copy(Path real, Path to, GameType mode) throws IOException {
        if (Files.exists(to)) {
            if (!is(to)) throw new IOException(to + " is no trial");
            Worlds.drop(to);
        }
        Worlds.clean(real, to);
        TrialWorld.mark(to, real.getFileName().toString());
        Path level = to.resolve("level.dat");
        CompoundTag all = NbtIo.readCompressed(level, NbtAccounter.unlimitedHeap()), data = all.getCompound("Data");
        data.remove("Player");
        data.putString("LevelName", data.getString("LevelName") + " (" + Component.translatable("mce.trial").getString() + ")");
        if (mode != null) data.putInt("GameType", mode.getId());
        data.putBoolean("allowCommands", true); // the editor has to open there
        NbtIo.writeCompressed(all, level);
    }

    private static void leave(Minecraft mc) {
        Component wait = Component.translatable("mce.trial.wait");
        mc.level.disconnect();
        mc.disconnect(new GenericMessageScreen(wait));
        mc.setScreen(new GenericMessageScreen(wait));
    }

    /** Back into the world it is a trial of; the copy goes away. */
    public static void end() {
        Minecraft mc = Minecraft.getInstance();
        Path now = world(), real = now == null ? null : TrialWorld.of(now).orElse(null);
        if (real == null) return;
        leave(mc);
        CompletableFuture.runAsync(
                        () -> {
                            try {
                                if (is(now)) Worlds.drop(now);
                            } catch (IOException e) {
                                LoggerFactory.getLogger("MCE/Look").warn("The trial is still there: {}", e.toString());
                            }
                        },
                        Util.ioPool())
                .thenRunAsync(() -> Worlds.open(real.getFileName().toString(), () -> mc.setScreen(new TitleScreen())), mc);
    }
}
