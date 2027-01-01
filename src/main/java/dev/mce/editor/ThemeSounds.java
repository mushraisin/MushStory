package dev.mce.editor;

import dev.mce.client.look.Layer;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** The sounds of the mechanics: heard, and taken from a file of the author. */
final class ThemeSounds extends ThemeScreen {
    private static final String[] TUNES = {"*.ogg", "*.wav", "*.mp3", "*.m4a", "*.flac", "*.opus"};

    ThemeSounds(Screen back) {
        super(back);
        Map<String, List<String>> all = new HashMap<>();
        Minecraft.getInstance()
                .getResourceManager()
                .listResources("sounds", f -> f.getNamespace().equals("mce") && f.getPath().endsWith(".ogg"))
                .keySet()
                .forEach(f -> {
                    String n = f.getPath().substring("sounds/".length()).replace(".ogg", "");
                    int cut = n.indexOf('_');
                    all.computeIfAbsent("sound." + (cut < 0 ? n : n.substring(0, cut)), k -> new ArrayList<>()).add(n);
                });
        for (String g : sorted(all.keySet())) {
            all.get(g).sort(null);
            groups.put(g, all.get(g));
        }
    }

    private static ResourceLocation file(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", "sounds/" + name + ".ogg");
    }

    private static String words(String name) {
        String key = "mce.editor.theme.sound." + name;
        return I18n.exists(key) ? I18n.get(key) : name.replace('_', ' ');
    }

    @Override
    boolean own(String name) {
        return Layer.has(file(name));
    }

    @Override
    void side(int x, int y, int w) {
        if (picked.isEmpty()) return;
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.theme.hear"), x + 8, y + 18, w, 18, this::hear)
                .icon(Icon.PLAY));
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.theme.take"), x + 8, y + 38, w, 18, () -> FileWindow.ask(
                                "mce.editor.theme.take", words(picked), TUNES, l -> take(l.get(0)), () -> {}))
                        .icon(Icon.FOLDER))
                .primary();
        if (own(picked))
            addRenderableWidget(new UiButton(Component.translatable("mce.editor.theme.usual"), x + 8, y + 58, w, 18, () -> put(picked, null))
                    .icon(Icon.LOOP));
    }

    private void hear() {
        minecraft.getSoundManager().stop();
        minecraft.getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("mce", picked)), 1, 1));
    }

    private void take(Path from) {
        String name = picked;
        if (from.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".ogg")) {
            try {
                put(name, Files.readAllBytes(from));
            } catch (IOException e) {
                message = "! " + e.getMessage();
            }
            return;
        }
        message = I18n.get("mce.editor.sound.turning");
        Thread t = new Thread(
                () -> {
                    byte[] all = Film.tone(from);
                    Minecraft.getInstance().execute(() -> {
                        if (all == null) message = "! " + I18n.get("mce.editor.sound.no_ffmpeg");
                        else put(name, all);
                    });
                },
                "mce-sound");
        t.setDaemon(true);
        t.start();
    }

    /** @param ogg null for the usual one */
    private void put(String name, byte[] ogg) {
        try {
            if (ogg == null) Layer.drop(file(name));
            else {
                dev.mce.client.sound.ClientSounds.open(ogg, false).close();
                Layer.put(file(name), ogg);
            }
            Minecraft.getInstance().getSoundManager().reload(); // it keeps what it has read
            message = I18n.get("mce.editor.menu.saved");
        } catch (IOException | RuntimeException e) {
            message = "! " + I18n.get("mce.editor.menu.bad_file");
        }
        if (minecraft.screen == this) rebuildWidgets();
    }

    @Override
    public void onFilesDrop(List<Path> all) {
        if (!all.isEmpty() && !picked.isEmpty()) take(all.get(0));
    }

    private int at(double mx, double my) {
        int i = (int) Math.floor((my - TOP - 5) / ROW);
        return mx < edge() + 5 || mx >= width - RIGHT - 5 || i < 0 || i >= groups.getOrDefault(group, List.of()).size() ? -1 : i;
    }

    @Override
    void middle(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my) {
        List<String> all = groups.getOrDefault(group, List.of());
        for (int i = 0; i < all.size(); i++) {
            int y = y0 + 4 + i * ROW;
            String s = all.get(i);
            if (s.equals(picked)) g.fill(x0, y - 2, x1, y + ROW - 3, Ui.picked());
            else if (i == at(mx, my)) g.fill(x0, y - 2, x1, y + ROW - 3, Ui.HOVER);
            g.drawString(font, Ui.fit(font, words(s), x1 - x0 - 10), x0 + 5, y, own(s) ? Ui.gold() : Ui.text());
        }
    }

    @Override
    void beside(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my) {
        if (!picked.isEmpty()) g.drawString(font, Ui.fit(font, words(picked), x1 - x0), x0, y0 + 2, Ui.gold());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i < 0) return super.mouseClicked(mx, my, button);
        pick(groups.get(group).get(i));
        hear();
        return true;
    }

    @Override
    public void onClose() {
        minecraft.getSoundManager().stop();
        super.onClose();
    }
}
