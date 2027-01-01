package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.client.look.Layer;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

/** Every word the player reads in the windows of the mechanics, in the language that is on now. */
final class ThemeWords extends ThemeScreen {
    /** Words only the author reads. */
    private static final Set<String> NOT = Set.of(
            "editor", "recipe", "anim", "group", "moves", "skins", "command", "validation", "configuration", "gamerule",
            "handshake", "together", "config", "style", "itemGroup", "look", "effect", "music", "rewind", "progress");

    private final ResourceLocation file;
    /** What the author has written, and what is there without it. */
    private final JsonObject mine;

    private final Map<String, String> usual = new HashMap<>();
    private String wanted = "";
    private UiField field, find;
    private int first;

    ThemeWords(Screen back) {
        super(back);
        String language = net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
        file = ResourceLocation.fromNamespaceAndPath("mce", "lang/" + language + ".json");
        mine = written();
        read(ResourceLocation.fromNamespaceAndPath("mce", "lang/en_us.json"));
        read(file);
        Map<String, List<String>> all = new HashMap<>();
        for (String k : usual.keySet()) {
            String[] p = k.split("\\.");
            String g = p[0].equals("mce") && p.length > 2 ? p[1] : p[0];
            if (!NOT.contains(g)) all.computeIfAbsent(g, x -> new ArrayList<>()).add(k);
        }
        for (String g : sorted(all.keySet())) {
            all.get(g).sort(null);
            groups.put(g, all.get(g));
        }
    }

    /** All words of the file as they are without the author; every pack can have some of them. */
    private void read(ResourceLocation id) {
        try {
            byte[] b = Layer.usual(id);
            if (b != null) parse(b).entrySet().forEach(e -> usual.put(e.getKey(), e.getValue().getAsString()));
        } catch (IOException | RuntimeException e) {
            message = "! " + e.getMessage();
        }
    }

    private JsonObject written() {
        try {
            return Layer.has(file) ? parse(Layer.now(file)) : new JsonObject();
        } catch (IOException | RuntimeException e) {
            message = "! " + e.getMessage();
            return new JsonObject();
        }
    }

    private static JsonObject parse(byte[] b) {
        return JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Override
    boolean own(String key) {
        return mine.has(key);
    }

    private String now(String key) {
        return mine.has(key) ? mine.get(key).getAsString() : usual.getOrDefault(key, key);
    }

    /** With something in the search the words of all mechanics are looked through. */
    private List<String> shown() {
        if (wanted.isBlank()) return groups.getOrDefault(group, List.of());
        String w = wanted.toLowerCase(Locale.ROOT).strip();
        return groups.values().stream()
                .flatMap(List::stream)
                .filter(k -> now(k).toLowerCase(Locale.ROOT).contains(w))
                .toList();
    }

    @Override
    void turned() {
        first = 0;
        wanted = "";
    }

    @Override
    protected void init() {
        super.init();
        find = new UiField(font, width - 154, 6, 146, 16);
        find.setHint(Component.translatable("mce.editor.home.find").withStyle(ChatFormatting.DARK_GRAY));
        find.setValue(wanted);
        find.setResponder(v -> {
            wanted = v;
            first = 0;
        });
        addRenderableWidget(find);
    }

    @Override
    void side(int x, int y, int w) {
        field = null;
        if (picked.isEmpty()) return;
        field = new UiField(font, x + 8, y + 74, w, 18);
        field.setMaxLength(400);
        field.setValue(now(picked));
        field.moveCursorToStart(false);
        addRenderableWidget(field);
        setInitialFocus(field);
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.theme.write"), x + 8, y + 96, w, 18, this::write)
                        .icon(Icon.CHECK))
                .primary();
        if (own(picked))
            addRenderableWidget(new UiButton(Component.translatable("mce.editor.theme.usual"), x + 8, y + 116, w, 18, () -> {
                        mine.remove(picked);
                        keep();
                    })
                    .icon(Icon.LOOP));
    }

    private void write() {
        String now = field.getValue(), was = usual.getOrDefault(picked, "");
        if (!holes(now).equals(holes(was))) {
            message = "! " + I18n.get("mce.editor.theme.holes", String.join(" ", holes(was)));
            return;
        }
        if (now.isEmpty() || now.equals(was)) mine.remove(picked);
        else mine.addProperty(picked, now);
        keep();
    }

    /** Places where the game puts a name or a number; without them it would show nothing there. */
    static List<String> holes(String s) {
        List<String> out = new ArrayList<>();
        var m = java.util.regex.Pattern.compile("%(\\d+\\$)?[sd%]").matcher(s);
        while (m.find()) out.add(m.group());
        out.sort(null);
        return out;
    }

    private void keep() {
        try {
            if (mine.size() == 0) Layer.drop(file);
            else Layer.put(file, mine.toString().getBytes(StandardCharsets.UTF_8));
            minecraft.getLanguageManager().onResourceManagerReload(minecraft.getResourceManager());
            message = I18n.get("mce.editor.menu.saved");
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
        rebuildWidgets();
    }

    // --- window ---

    private int at(double mx, double my) {
        if (mx < edge() + 5 || mx >= width - RIGHT - 5 || my < TOP + 5 || my >= height - FOOT - 4) return -1;
        int i = first + (int) Math.floor((my - TOP - 5) / ROW);
        return i < shown().size() ? i : -1;
    }

    @Override
    void middle(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my) {
        List<String> all = shown();
        int over = at(mx, my);
        for (int i = first; i < all.size(); i++) {
            int y = y0 + 4 + (i - first) * ROW;
            if (y + ROW > y1) break;
            String k = all.get(i);
            if (k.equals(picked)) g.fill(x0, y - 2, x1, y + ROW - 3, Ui.picked());
            else if (i == over) g.fill(x0, y - 2, x1, y + ROW - 3, Ui.HOVER);
            String s = now(k).replace('\n', ' ').replaceAll("%(\\d+\\$)?s", "...");
            g.drawString(font, Ui.fit(font, s, x1 - x0 - 10), x0 + 5, y, own(k) ? Ui.gold() : Ui.text());
        }
    }

    @Override
    void beside(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my) {
        if (picked.isEmpty()) return;
        g.drawString(font, I18n.get("mce.editor.theme.was"), x0, y0, Ui.gold());
        int y = y0 + 12;
        for (var row : Ui.rows(font, usual.getOrDefault(picked, ""), x1 - x0, 5)) {
            g.drawString(font, row, x0, y, Ui.soft());
            y += Ui.ROW;
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i < 0) return super.mouseClicked(mx, my, button);
        pick(shown().get(i));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (super.mouseScrolled(mx, my, dx, dy)) return true;
        first = Math.clamp(first - (int) Math.signum(dy) * 3, 0, Math.max(0, shown().size() - 8));
        return true;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (field != null && field.isFocused() && code == GLFW.GLFW_KEY_ENTER) {
            write();
            return true;
        }
        return super.keyPressed(code, scan, mods);
    }
}
