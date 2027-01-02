package dev.mce.editor;

import dev.mce.client.menu.GameFile;
import dev.mce.client.menu.Menus;
import dev.mce.client.menu.Trial;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import dev.mce.runtime.save.Beginning;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;

/** The whole game for players as one file (D208): this world with its stories, the menu, the look and the mods. */
final class GameScreen extends Screen {
    private static final List<String> MODES = List.of("survival", "adventure", "same");
    private static final int TOP = 40, ROW = 22;

    private final Screen back;
    private final Menus menus;
    private String name, version = "1.0.0", sure = "";
    private int mode;
    private boolean busy;
    private List<String> said = List.of();
    private Beginning.Changes changes;
    private Beginning.Hour hour = Beginning.Hour.MORNING;
    private boolean hands = true;

    GameScreen(Screen back, Menus menus) {
        super(Component.translatable("mce.editor.game"));
        this.back = back;
        this.menus = menus;
    }

    private int wide() {
        return Math.min(330, (width - 30) / 2);
    }

    private int left() {
        return width / 2 - wide() - 5;
    }

    private int right() {
        return width / 2 + 5;
    }

    @Override
    protected void init() {
        if (name == null) {
            name = minecraft.getSingleplayerServer().getWorldData().getLevelName();
            look(s -> {});
        }
        game(left() + 10, wide() - 20);
        beginning(right() + 10, wide() - 20);
        addRenderableWidget(new UiButton(
                        Component.translatable("mce.editor.packs.folder"), 10, height - 26, 150, 18, this::folder)
                .icon(Icon.FOLDER));
        addRenderableWidget(new UiButton(Component.translatable("gui.back"), width - 80, height - 26, 70, 18, this::onClose));
    }

    private void game(int x, int w) {
        int y = TOP + 24;
        UiField n = field(x + 70, y, w - 130, name, 40, s -> name = s);
        n.setTooltip(Tooltip.create(Component.translatable("mce.editor.game.name.tip")));
        UiField v = field(x + w - 54, y, 54, version, 16, s -> version = s);
        v.setFilter(s -> s.matches("[0-9A-Za-z.-]{0,16}"));
        v.setTooltip(Tooltip.create(Component.translatable("mce.editor.game.version")));
        UiButton m = new UiButton(
                Component.translatable("mce.editor.game.mode." + MODES.get(mode)), x + 70, y + ROW, w - 70, 18, () -> {
                    mode = (mode + 1) % MODES.size();
                    rebuildWidgets();
                });
        m.setTooltip(Tooltip.create(Component.translatable("mce.editor.game.mode.tip")));
        addRenderableWidget(m);
        UiButton make = new UiButton(
                        Component.translatable(busy ? "mce.editor.game.busy" : "mce.editor.game.make"),
                        x + 70,
                        y + 2 * ROW + 2,
                        w - 70,
                        20,
                        this::make)
                .icon(Icon.CHECK);
        make.active = !busy && !name.isBlank() && !version.isBlank();
        addRenderableWidget(make);
    }

    private void beginning(int x, int w) {
        int y = TOP + 24;
        UiButton h = new UiButton(
                Component.translatable("mce.editor.begin.hour." + hour.name().toLowerCase(java.util.Locale.ROOT)), x + 70, y, w - 70, 18, () -> {
                    var all = Beginning.Hour.values();
                    hour = all[(hour.ordinal() + 1) % all.length];
                    look(s -> Beginning.get(s).hour(hour));
                });
        h.setTooltip(Tooltip.create(Component.translatable("mce.editor.begin.hour.tip")));
        addRenderableWidget(h);
        UiButton b = new UiButton(Component.translatable("mce.editor.begin.hands." + hands), x + 70, y + ROW, w - 70, 18, () -> {
            hands = !hands;
            look(s -> Beginning.get(s).hands(hands));
        });
        b.setTooltip(Tooltip.create(Component.translatable("mce.editor.begin.hands.tip")));
        addRenderableWidget(b);
        boolean trial = Trial.here();
        UiButton play = new UiButton(Component.translatable(trial ? "mce.trial.end" : "mce.editor.begin.play"), x, y + 2 * ROW + 2, w, 20, () -> {
                    if (trial) Trial.end();
                    else Trial.begin(as());
                })
                .icon(trial ? Icon.BACK : Icon.PLAY)
                .primary();
        play.setTooltip(Tooltip.create(Component.translatable("mce.editor.begin.play.tip")));
        addRenderableWidget(play);
        int low = height - 36 - ROW;
        ask("back", x, low, w / 2 - 3, Icon.UNDO, Beginning::anew);
        ask("keep", x + w / 2 + 3, low, w - w / 2 - 3, Icon.CHECK, Beginning::keep);
    }

    /** It cannot be taken back, so it is asked for twice. */
    private void ask(String what, int x, int y, int w, Icon icon, Consumer<MinecraftServer> does) {
        boolean again = sure.equals(what);
        UiButton b = new UiButton(Component.translatable(again ? "mce.editor.begin.sure" : "mce.editor.begin." + what), x, y, w, 18, () -> {
                    sure = again ? "" : what;
                    if (again) look(does);
                    else rebuildWidgets();
                })
                .icon(icon);
        b.setTooltip(Tooltip.create(Component.translatable("mce.editor.begin." + what + ".tip")));
        b.active = changes != null && (!changes.none() || what.equals("back"));
        addRenderableWidget(b);
    }

    /** Does something in the world and looks how it is there then. */
    private void look(Consumer<MinecraftServer> does) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        CompletableFuture.supplyAsync(
                        () -> {
                            does.accept(server);
                            hour = Beginning.get(server).hour();
                            hands = Beginning.get(server).hands();
                            return Beginning.changes(server);
                        },
                        server)
                .whenCompleteAsync(
                        (c, e) -> {
                            if (e != null) org.slf4j.LoggerFactory.getLogger("MCE/Editor").error("The beginning of the game", e);
                            changes = c;
                            if (minecraft.screen == this) rebuildWidgets();
                        },
                        minecraft);
    }

    private GameType as() {
        return mode == 0 ? GameType.SURVIVAL : mode == 1 ? GameType.ADVENTURE : null;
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
        GameFile.Order o = new GameFile.Order(
                name.strip(),
                version,
                as(),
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
        int x = left() + 10, y = TOP + 24, w = wide() - 20, low = height - 32;
        Ui.panel(g, left(), TOP, left() + wide(), low);
        g.drawString(font, I18n.get("mce.editor.game.file"), x, TOP + 8, Ui.gold());
        g.drawString(font, I18n.get("mce.editor.game.name"), x, y + 4, Ui.soft());
        g.drawString(font, I18n.get("mce.editor.game.mode"), x, y + ROW + 5, Ui.soft());
        int at = y + 3 * ROW + 8;
        List<String> lines = said.isEmpty() ? List.of(I18n.get("mce.editor.game.what"), I18n.get("mce.editor.game.how")) : said;
        for (String s : lines) at = words(g, s, x, at, w, s.startsWith("!") ? Ui.red() : said.isEmpty() ? Ui.muted() : Ui.text());

        x = right() + 10;
        Ui.panel(g, right(), TOP, right() + wide(), low);
        g.drawString(font, I18n.get("mce.editor.begin"), x, TOP + 8, Ui.gold());
        g.drawString(font, I18n.get("mce.editor.begin.hour"), x, y + 5, Ui.soft());
        g.drawString(font, I18n.get("mce.editor.begin.hands"), x, y + ROW + 5, Ui.soft());
        at = y + 3 * ROW + 8;
        if (changes != null && changes.none()) at = words(g, I18n.get("mce.editor.begin.none"), x, at, w, Ui.text());
        else if (changes != null) {
            at = words(g, I18n.get("mce.editor.begin.changed"), x, at, w, Ui.text()) - 4;
            at = count(g, "people", changes.people(), x, at, w);
            at = count(g, "blocks", changes.blocks(), x, at, w);
            at = count(g, "by_hand", changes.byHand(), x, at, w);
            at = count(g, "things", changes.things(), x, at, w) + 6;
        }
        words(g, I18n.get(changes != null && changes.full() ? "mce.editor.begin.full" : "mce.editor.begin.what"), x, at, w, Ui.muted());
        for (var part : renderables) part.render(g, mx, my, partial);
    }

    private int words(GuiGraphics g, String s, int x, int y, int w, int ink) {
        for (var row : font.split(Component.literal(s), w)) {
            g.drawString(font, row, x, y, ink);
            y += 11;
        }
        return y + 6;
    }

    private int count(GuiGraphics g, String what, int n, int x, int y, int w) {
        if (n == 0) return y;
        String many = Integer.toString(n);
        g.drawString(font, I18n.get("mce.editor.begin." + what), x + 8, y, Ui.soft());
        g.drawString(font, many, x + w - font.width(many), y, Ui.text());
        return y + 12;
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
