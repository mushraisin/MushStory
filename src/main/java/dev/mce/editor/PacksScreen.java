package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.MenusEvent;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import dev.mce.runtime.authoring.AuthoringService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;

/** A story as one file (D203): it is saved, given to others and put into another world. */
final class PacksScreen extends Screen implements Side.On, TopBar.On {
    private static final int TOP = 68, ROW = 30;

    private final Screen back;
    private final EditorSession session;
    private final SuggestBox box = new SuggestBox();
    private final List<JsonObject> files = new ArrayList<>();
    private String story, version = "1.0.0", said = "", sure = "";
    private boolean asked;
    private int first;
    private TopBar bar;

    PacksScreen(Screen back, EditorSession session, String story) {
        super(Component.translatable("mce.editor.packs"));
        this.back = back;
        this.session = session;
        this.story = story;
    }

    @Override
    protected void init() {
        session.onPacks = this::told;
        if (!asked) session.request("packs", "", "");
        asked = true;
        bar = new TopBar(this, left(), this::addRenderableWidget).back(this::onClose);
        int at = Math.min(left() + 290, width - 188); // a small window has less room for the name of the story
        addRenderableWidget(new UiButton(
                        Component.translatable("mce.editor.state.story", session.names.words(story)), left() + 16, 28, at - left() - 90, 18, this::stories)
                .icon(Icon.FOLDER));
        UiField v = new UiField(font, at - 68, 29, 60, 16);
        v.setValue(version);
        v.setFilter(s -> s.matches("[0-9A-Za-z.-]{0,16}"));
        v.setResponder(s -> version = s);
        v.setTooltip(Tooltip.create(Component.translatable("mce.editor.packs.version")));
        addRenderableWidget(v);
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.packs.save"), at, 28, 150, 18, () -> {
                    if (!version.isBlank()) session.request("packs", "save", story + " " + version);
                })
                .icon(Icon.CHECK));
        Component away = Component.translatable("mce.editor.map.erase");
        UiButton bin = new UiButton(away, at + 154, 28, 18, 18, () -> session.erase.story(this, story)).icon(Icon.TRASH);
        bin.setTooltip(Tooltip.create(away));
        addRenderableWidget(bin);
        for (int i = first; i < files.size() && y(i) + ROW <= height - 36; i++) row(files.get(i), y(i));
        if (minecraft.hasSingleplayerServer()) { // else the files lie on another computer
            int w = Math.min(150, (width - left() - 16) / 3 - 6);
            below(0, w, "mce.editor.packs.bring", Icon.PLUS, this::bring);
            below(1, w, "mce.editor.packs.folder", Icon.FOLDER, this::folder);
            below(2, w, "mce.editor.game", Icon.STAR, () -> minecraft.setScreen(
                    new GameScreen(this, NeoForge.EVENT_BUS.post(new MenusEvent()).menus())));
        }
    }

    private int left() {
        return session.side.left(width);
    }

    @Override
    public void go(Runnable then) {
        then.run();
    }

    @Override
    public String here() {
        return "packs";
    }

    private void below(int i, int w, String key, Icon icon, Runnable does) {
        addRenderableWidget(new UiButton(Component.translatable(key), left() + 10 + i * (w + 6), height - 26, w, 18, does).icon(icon));
    }

    private int y(int i) {
        return TOP + 4 + (i - first) * ROW;
    }

    private void row(JsonObject o, int y) {
        if (o.has("broken")) return;
        String file = o.get("file").getAsString();
        boolean over = o.get("here").getAsBoolean();
        String key = !over ? "mce.editor.packs.put" : sure.equals(file) ? "mce.editor.packs.sure" : "mce.editor.packs.over";
        UiButton b = new UiButton(Component.translatable(key), width - 176, y + 3, 160, 18, () -> {
            if (over && !sure.equals(file)) sure = file;
            else {
                sure = "";
                session.request("packs", "load", file);
            }
            again();
        });
        if (over) b.setTooltip(Tooltip.create(Component.translatable("mce.editor.packs.over.tip")));
        addRenderableWidget(b);
    }

    private void told(JsonObject body) {
        files.clear();
        for (JsonElement e : body.getAsJsonArray("files")) files.add(e.getAsJsonObject());
        if (body.has("said")) {
            said = EditorText.message(body.get("said").getAsString());
            session.request("list", "", ""); // another story may be there now
        }
        again();
    }

    private void again() {
        if (minecraft.screen == this) rebuildWidgets();
    }

    /** This story is not there any more. */
    void gone(String ns) {
        story = session.known.stories().stream().filter(s -> !s.equals(ns)).findFirst().orElse(story);
        session.request("packs", "", "");
        again();
    }

    private void stories() {
        List<Suggest.Option> all = session.known.stories().stream()
                .map(ns -> new Suggest.Option(ns + ":", session.names.words(ns)))
                .toList();
        box.near(left() + 16, 48);
        box.open(all, o -> {
            story = o.value().substring(0, o.value().length() - 1);
            again();
        });
    }

    private void bring() {
        FileWindow.ask("mce.editor.packs.bring", "MCE", new String[] {"*.mcepack"}, this::bring, () -> {});
    }

    private void bring(List<Path> from) {
        try {
            Files.createDirectories(AuthoringService.libraryDir());
            for (Path f : from)
                Files.copy(
                        f,
                        AuthoringService.libraryDir().resolve(f.getFileName().toString()),
                        StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            said = EditorText.message("mce.editor.error:" + e.getMessage());
        }
        session.request("packs", "", "");
    }

    private void folder() {
        try {
            Files.createDirectories(AuthoringService.exportDir());
            Util.getPlatform().openFile(AuthoringService.exportDir().toFile());
        } catch (IOException e) {
            said = EditorText.message("mce.editor.error:" + e.getMessage());
        }
    }

    @Override
    public void onFilesDrop(List<Path> dropped) {
        if (minecraft.hasSingleplayerServer())
            bring(dropped.stream().filter(p -> p.toString().endsWith(".mcepack")).toList());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (box.visible()) return box.click(mx, my) || true;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (box.visible()) return box.scroll(mx, my, -(int) Math.signum(dy));
        first = Math.clamp(first - (int) Math.signum(dy), 0, Math.max(0, files.size() - (height - 40 - TOP) / ROW));
        again();
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return box.visible() ? box.type(c) : super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        return box.visible() ? box.key(key) || true : super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        bar.render(g, Icon.SAVE, title.getString() + (said.isEmpty() ? "" : "  -  " + said), false);
        Ui.panel(g, left() + 6, 23, width - 8, 52);
        Ui.panel(g, left() + 6, TOP - 8, width - 8, height - 32);
        if (files.isEmpty()) g.drawString(font, I18n.get("mce.editor.packs.none"), left() + 16, TOP + 4, Ui.muted());
        for (int i = first; i < files.size() && y(i) + ROW <= height - 36; i++) {
            JsonObject o = files.get(i);
            boolean bad = o.has("broken");
            Icon.FOLDER.draw(g, left() + 16, y(i) + 6, bad ? Ui.muted() : Ui.gold());
            String name = bad
                    ? o.get("file").getAsString()
                    : session.names.words(o.get("story").getAsString()) + "  " + o.get("version").getAsString();
            String about = bad
                    ? I18n.get("mce.editor.packs.broken")
                    : o.get("file").getAsString() + ", "
                            + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(new Date(o.get("time").getAsLong()));
            g.drawString(font, Ui.fit(font, name, width - left() - 220), left() + 32, y(i) + 2, Ui.text());
            g.drawString(font, Ui.fit(font, about, width - left() - 220), left() + 32, y(i) + 13, Ui.muted());
        }
        for (var w : renderables) w.render(g, mx, my, partial);
        box.render(g, font, mx, my, width - 12, height - 34);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }
}
