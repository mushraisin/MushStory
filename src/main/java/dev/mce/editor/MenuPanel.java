package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.menu.Entrance;
import dev.mce.client.menu.MenuDef;
import dev.mce.client.menu.MenuPaint;
import dev.mce.client.menu.MenuPart;
import dev.mce.client.menu.Worlds;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** What the picked thing of the main menu has, or the background when none is picked (D71). */
final class MenuPanel {
    private static final int WIDE = 184, ROW = 20, LABEL = 68;

    private record Label(String text, int y) {}

    private final MenuEditor in;
    private final List<Label> labels = new ArrayList<>();
    private String title = "";
    private int x, y, high;

    MenuPanel(MenuEditor in) {
        this.in = in;
    }

    boolean over(double mx, double my) {
        return mx >= x && mx < x + WIDE && my >= y && my < y + high;
    }

    void build() {
        labels.clear();
        JsonObject o = in.board.part();
        y = 8;
        high = 20;
        boolean right =
                o == null || MenuPart.of(o).left(in.width) + MenuPart.of(o).w() / 2 < in.width * 0.55;
        x = right ? in.width - WIDE - 8 : 8;
        if (o == null) background(in.board.doc);
        else part(o, MenuPart.of(o));
        high += 4;
    }

    private int row(String label) {
        labels.add(new Label(I18n.get(label), y + high + 4));
        high += ROW;
        return y + high - ROW;
    }

    private UiButton button(int from, int top, int w, Component text, Runnable does) {
        return in.widget(new UiButton(text, x + from, top, w, 16, does));
    }

    /** A button over the room for values. */
    private UiButton value(String label, String text, boolean clear, Runnable does) {
        int top = row(label);
        return button(LABEL, top, WIDE - LABEL - (clear ? 24 : 6), Component.literal(text), does);
    }

    /** The cross behind a value that takes it away. */
    private void cross(JsonObject o, String key) {
        button(WIDE - 22, y + high - ROW, 16, Component.translatable("mce.editor.menu.clear"), () -> {
                    in.board.remember();
                    o.remove(key);
                    in.again();
                })
                .icon(Icon.CROSS);
    }

    private void field(String label, String text, Consumer<String> to) {
        int top = row(label);
        UiField f = in.widget(new UiField(in.getMinecraft().font, x + LABEL, top, WIDE - LABEL - 6, 16));
        f.setMaxLength(256);
        f.setValue(text);
        f.moveCursorToStart(false);
        boolean[] first = {true};
        f.setResponder(s -> {
            if (first[0]) in.board.remember();
            first[0] = false;
            to.accept(s);
        });
    }

    private void choose(int top, List<String> words, java.util.function.IntConsumer to) {
        in.choice.open(in.getMinecraft().font, x + LABEL, top + 17, in.width, in.height, words, to);
    }

    private void part(JsonObject o, MenuPart p) {
        title = I18n.get("mce.editor.menu.is_" + p.kind());
        if (!p.kind().equals(MenuPart.PICTURE))
            field("mce.editor.menu.words", MenuPaint.words(p), s -> o.addProperty("text", s));
        if (p.kind().equals(MenuPart.BUTTON)) acts(o, p);
        if (!p.kind().equals(MenuPart.PICTURE)) color(o, "color", "mce.editor.menu.color", p.color());
        if (!p.kind().equals(MenuPart.TEXT)) {
            boolean has = !p.file().isBlank();
            String name = has ? p.file().replaceFirst(".*/", "") : I18n.get("mce.editor.menu.file");
            value(
                            "mce.editor.menu.own_picture",
                            name,
                            has,
                            () -> in.ask("mce.editor.menu.picture", LookTake.PICTURES, f -> picture(o, f)))
                    .icon(Icon.FOLDER);
            if (has) cross(o, "file");
        }
        if (p.kind().equals(MenuPart.PICTURE)) {
            way(o, "intro", p.intro());
            way(o, "outro", p.outro());
        }
        int top = y + high + 2, w = (WIDE - 15) / 2;
        button(6, top, w, Component.translatable("mce.editor.menu.copy"), () -> {
                    in.board.copy(in.width, in.height);
                    in.again();
                })
                .icon(Icon.COPY);
        button(9 + w, top, w, Component.translatable("mce.editor.menu.remove"), () -> {
                    in.board.remove();
                    in.again();
                })
                .icon(Icon.TRASH);
        high += ROW + 2;
    }

    /** How a picture comes or goes; what is chosen is shown at once. */
    private void way(JsonObject o, String key, String now) {
        List<String> ids = new ArrayList<>(List.of("", Entrance.SOFT));
        if (!ids.contains(now)) ids.add(now);
        List<String> words = ids.stream().map(MenuPanel::wayWord).toList();
        int top = y + high;
        value(
                "mce.editor.menu." + key,
                wayWord(now),
                false,
                () -> choose(top, words, i -> {
                    in.board.remember();
                    if (i == 0) o.remove(key);
                    else o.addProperty(key, ids.get(i));
                    in.menus.paint.entrance.show(key.equals("outro"));
                    in.again();
                }));
    }

    private static String wayWord(String id) {
        if (id.isEmpty()) return I18n.get("mce.editor.menu.way.once");
        return I18n.get(id.equals(Entrance.SOFT) ? "mce.editor.menu.way.soft" : "mce.editor.menu.way.own");
    }

    private void acts(JsonObject o, MenuPart p) {
        List<String> words = MenuPart.ACTS.stream()
                .map(a -> I18n.get("mce.editor.menu.act." + a))
                .toList();
        int[] top = {0};
        value(
                "mce.editor.menu.does",
                I18n.get("mce.editor.menu.act." + p.act()),
                false,
                () -> choose(top[0], words, i -> {
                    in.board.remember();
                    o.addProperty("do", MenuPart.ACTS.get(i));
                    o.remove("arg");
                    in.again();
                }));
        top[0] = y + high - ROW;
        if (p.act().equals("new_game")) {
            int at = top[0] + ROW;
            String name = p.arg().isEmpty() ? I18n.get("mce.editor.menu.world_new") : p.arg();
            value("mce.editor.menu.world", name, false, () -> worlds(o, at));
        } else if (MenuPart.asks(p.act()))
            field("mce.editor.menu.arg." + p.act(), p.arg(), s -> o.addProperty("arg", s.strip()));
        if (p.file().isBlank())
            value("mce.editor.menu.frame", I18n.get(p.frame() ? "gui.yes" : "gui.no"), false, () -> {
                in.board.remember();
                o.addProperty("frame", !p.frame());
                in.again();
            });
    }

    /** Which world a new game is a copy of. */
    private void worlds(JsonObject o, int top) {
        Worlds.all()
                .thenAcceptAsync(
                        l -> {
                            List<String> ids = new ArrayList<>(), words = new ArrayList<>();
                            ids.add("");
                            words.add(I18n.get("mce.editor.menu.world_new"));
                            // the one that is open now cannot be listed by the game
                            var server = in.getMinecraft().getSingleplayerServer();
                            if (server != null) {
                                Path root = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
                                ids.add(root.normalize().getFileName().toString());
                                words.add(server.getWorldData().getLevelName() + "  (" + ids.get(1) + ")");
                            }
                            l.stream()
                                    .filter(s -> !ids.contains(s.getLevelId()))
                                    .forEach(s -> {
                                        ids.add(s.getLevelId());
                                        words.add(s.getLevelName() + "  (" + s.getLevelId() + ")");
                                    });
                            choose(top, words, i -> {
                                in.board.remember();
                                o.addProperty("arg", ids.get(i));
                                in.again();
                            });
                        },
                        in.getMinecraft());
    }

    private void color(JsonObject o, String key, String label, Integer now) {
        String text = now == null ? I18n.get("mce.editor.menu.usual") : LookTake.hex(now);
        int top = y + high;
        value(
                label,
                text,
                now != null,
                () -> in.color.open(
                        Math.min(x + LABEL, in.width - 140),
                        Math.min(top + 18, in.height - ColorBox.HEIGHT - 4),
                        now == null ? 0xFFFFFF : now & 0xFFFFFF,
                        in.board::remember,
                        c -> o.addProperty(key, LookTake.hex(c))));
        if (now != null) cross(o, key);
    }

    private boolean picture(JsonObject o, Path file) {
        String name = LookTake.picture(in.menus.looks.files, file, null);
        if (name == null) return false;
        in.menus.looks.pictures.forget();
        in.board.remember();
        o.addProperty("file", name);
        return true;
    }

    boolean tune(Path file) {
        String name = LookTake.tune(in.menus.looks.files, file);
        if (name == null) return false;
        in.board.remember();
        in.board.doc.addProperty("music", name);
        return true;
    }

    private void background(JsonObject o) {
        MenuDef m = MenuDef.of(o);
        title = I18n.get("mce.editor.menu.background");
        value("mce.editor.menu.on", I18n.get(m.on() ? "gui.yes" : "gui.no"), false, () -> {
            in.board.remember();
            o.addProperty("on", !m.on());
            in.again();
        });
        int top = y + high;
        List<String> words = MenuDef.BACKS.stream()
                .map(b -> I18n.get("mce.editor.menu.back." + b))
                .toList();
        value(
                "mce.editor.menu.back",
                I18n.get("mce.editor.menu.back." + m.back()),
                false,
                () -> choose(top, words, i -> {
                    in.board.remember();
                    o.addProperty("back", MenuDef.BACKS.get(i));
                    o.remove("file");
                    in.again();
                }));
        if (m.back().equals("picture") || m.back().equals("film")) {
            boolean film = m.back().equals("film");
            String name = m.file().isBlank()
                    ? I18n.get("mce.editor.menu.file")
                    : m.file().replaceFirst(".*/", "");
            value(
                            "mce.editor.menu.own_" + m.back(),
                            name,
                            false,
                            () -> in.ask(
                                    "mce.editor.menu.back." + m.back(),
                                    film ? LookTake.FILMS : LookTake.PICTURES,
                                    film ? in::film : f -> picture(o, f)))
                    .icon(Icon.FOLDER);
        }
        if (m.back().equals("color")) color(o, "color", "mce.editor.menu.back_color", m.color());
        dim(o, m);
        boolean has = !m.music().isBlank();
        value(
                        "mce.editor.menu.music",
                        has ? m.music().replaceFirst(".*/", "") : I18n.get("mce.editor.menu.file"),
                        has,
                        () -> in.ask("mce.editor.menu.music", LookTake.TUNES, this::tune))
                .icon(Icon.FOLDER);
        if (has) cross(o, "music");
    }

    private void dim(JsonObject o, MenuDef m) {
        int top = row("mce.editor.menu.dim"), now = Math.round(m.dim() * 20);
        for (int k = -1; k <= 1; k += 2) {
            int to = Math.clamp(now + k, 0, 20);
            button(k < 0 ? LABEL : WIDE - 24, top, 18, Component.literal(k < 0 ? "-" : "+"), () -> {
                in.board.remember();
                o.addProperty("dim", to / 20.0);
                in.again();
            });
        }
        labels.add(new Label("%" + now * 5, top + 4));
    }

    void render(GuiGraphics g, int mx, int my) {
        var font = in.getMinecraft().font;
        Ui.panel(g, x, y, x + WIDE, y + high);
        g.drawString(font, title, x + 8, y + 6, Ui.gold());
        Ui.rule(g, x + 8, x + WIDE - 8, y + 16, Ui.gold(), 0.6f);
        for (Label l : labels) {
            if (l.text.startsWith("%")) {
                String s = l.text.substring(1) + "%";
                Ui.centered(g, font, s, x + (LABEL + 18 + WIDE - 24) / 2f, l.y, Ui.text());
            } else g.drawString(font, Ui.fit(font, l.text, LABEL - 11), x + 8, l.y, Ui.soft(), false);
        }
    }
}
