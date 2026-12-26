package dev.mce.editor;

import dev.mce.client.menu.GameFile;
import dev.mce.client.menu.Menus;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;

/** The whole game for players as one file (D208): this world with its stories, the menu, the look and the mods. */
final class GameScreen extends Screen {
    private static final List<String> MODES = List.of("survival", "adventure", "same");
    private static final int WIDE = 330;

    private final Screen back;
    private final Menus menus;
    private String name, version = "1.0.0";
    private int mode;
    private boolean busy;
    private List<String> said = List.of();

    GameScreen(Screen back, Menus menus) {
        super(Component.translatable("mce.editor.game"));
        this.back = back;
        this.menus = menus;
    }

    @Override
    protected void init() {
        if (name == null) name = minecraft.getSingleplayerServer().getWorldData().getLevelName();
        int x = (width - WIDE) / 2, y = 52;
        UiField n = field(x + 90, y, 160, name, 40, s -> name = s);
        n.setTooltip(Tooltip.create(Component.translatable("mce.editor.game.name.tip")));
        UiField v = field(x + 256, y, 64, version, 16, s -> version = s);
        v.setFilter(s -> s.matches("[0-9A-Za-z.-]{0,16}"));
        v.setTooltip(Tooltip.create(Component.translatable("mce.editor.game.version")));
        UiButton m = new UiButton(
                Component.translatable("mce.editor.game.mode." + MODES.get(mode)), x + 90, y + 24, 230, 18, () -> {
                    mode = (mode + 1) % MODES.size();
                    rebuildWidgets();
                });
        m.setTooltip(Tooltip.create(Component.translatable("mce.editor.game.mode.tip")));
        addRenderableWidget(m);
        UiButton make = new UiButton(
                        Component.translatable(busy ? "mce.editor.game.busy" : "mce.editor.game.make"),
                        x + 90,
                        y + 50,
                        230,
                        20,
                        this::make)
                .icon(Icon.CHECK);
        make.active = !busy && !name.isBlank() && !version.isBlank();
        addRenderableWidget(make);
        addRenderableWidget(new UiButton(
                        Component.translatable("mce.editor.packs.folder"), 10, height - 26, 150, 18, this::folder)
                .icon(Icon.FOLDER));
        addRenderableWidget(new UiButton(Component.translatable("gui.back"), width - 80, height - 26, 70, 18, this::onClose));
    }

    private UiField field(int x, int y, int w, String value, int most, java.util.function.Consumer<String> to) {
        UiField f = new UiField(font, x, y, w, 16);
        f.setMaxLength(most);
        f.setValue(value);
        f.setResponder(to);
        addRenderableWidget(f);
        return f;
    }

    private void make() {
        var server = minecraft.getSingleplayerServer();
        GameType as = mode == 0 ? GameType.SURVIVAL : mode == 1 ? GameType.ADVENTURE : null;
        GameFile.Order o = new GameFile.Order(
                name.strip(),
                version,
                as,
                menus.doc(),
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize(),
                List.copyOf(minecraft.getResourcePackRepository().getSelectedIds()));
        busy = true;
        said = List.of();
        rebuildWidgets();
        CompletableFuture.runAsync(() -> server.saveEverything(true, true, true), server)
                .thenApplyAsync(
                        x -> {
                            try {
                                return GameFile.make(o);
                            } catch (IOException e) {
                                throw new UncheckedIOException(e);
                            }
                        },
                        Util.ioPool())
                .whenCompleteAsync((d, e) -> done(d, e), minecraft);
    }

    private void done(GameFile.Done d, Throwable e) {
        busy = false;
        List<String> all = new ArrayList<>();
        if (e != null) {
            org.slf4j.LoggerFactory.getLogger("MCE/Editor").error("No file of the game", e);
            all.add("! " + (e.getCause() == null ? e : e.getCause()).getMessage());
        } else {
            all.add(I18n.get("mce.editor.game.done", d.file().getFileName().toString()));
            all.add(I18n.get(d.button() ? "mce.editor.game.by_button" : "mce.editor.game.by_list"));
            if (!d.mod()) all.add("! " + I18n.get("mce.editor.game.no_mod"));
        }
        said = all;
        if (minecraft.screen == this) rebuildWidgets();
    }

    private void folder() {
        try {
            var dir = GameFile.file("x", "1").getParent();
            Files.createDirectories(dir);
            Util.getPlatform().openFile(dir.toFile());
        } catch (IOException e) {
            said = List.of("! " + e.getMessage());
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        g.drawString(font, title, 12, 12, Ui.gold());
        int x = (width - WIDE) / 2;
        Ui.panel(g, x - 10, 40, x + WIDE, Math.min(height - 34, 216));
        g.drawString(font, I18n.get("mce.editor.game.name"), x, 56, Ui.soft());
        g.drawString(font, I18n.get("mce.editor.game.mode"), x, 81, Ui.soft());
        int y = 134;
        List<String> lines = said.isEmpty() ? List.of(I18n.get("mce.editor.game.what"), I18n.get("mce.editor.game.how")) : said;
        for (String s : lines) {
            int ink = s.startsWith("!") ? Ui.red() : said.isEmpty() ? Ui.muted() : Ui.text();
            for (var row : font.split(Component.literal(s), WIDE - 16)) {
                g.drawString(font, row, x, y, ink);
                y += 11;
            }
            y += 6;
        }
        for (var w : renderables) w.render(g, mx, my, partial);
    }

    /** The game stands still, so nothing changes in the world while it is read. */
    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void onClose() {
        if (!busy) minecraft.setScreen(back);
    }
}
