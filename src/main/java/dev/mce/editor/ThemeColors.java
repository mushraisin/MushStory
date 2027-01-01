package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.look.Layer;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Colours of the mechanics that are in no picture: the sky of a duel, ink, light of a rune. */
final class ThemeColors extends ThemeScreen {
    private static final int HIGH = 20;

    private final Map<String, Tint> all = new HashMap<>();
    private final ColorBox box = new ColorBox();
    private final Deque<JsonObject> undo = new ArrayDeque<>();
    private JsonObject mine = new JsonObject();

    ThemeColors(Screen back) {
        super(back);
        Map<String, List<String>> by = new HashMap<>();
        for (Tint t : Tint.values()) {
            all.put(t.id(), t);
            by.computeIfAbsent("tint." + t.group, k -> new ArrayList<>()).add(t.id());
            if (t.now() != t.usual) mine.addProperty(t.id(), LookTake.hex(t.now()));
        }
        for (String g : sorted(by.keySet())) groups.put(g, by.get(g));
    }

    @Override
    boolean own(String id) {
        return mine.has(id);
    }

    @Override
    void side(int x, int y, int w) {
        int by = height - FOOT - 24;
        boolean own = groups.getOrDefault(group, List.of()).stream().anyMatch(this::own);
        if (own)
            addRenderableWidget(new UiButton(Component.translatable("mce.editor.theme.usual"), x + 8, by, w, 18, () -> {
                        undo.push(mine.deepCopy());
                        if (!picked.isEmpty()) mine.remove(picked);
                        else groups.get(group).forEach(mine::remove);
                        keep();
                    })
                    .icon(Icon.LOOP));
        if (undo.isEmpty()) return;
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.theme.undo"), x + 8, by - 20, w, 18, () -> {
                    mine = undo.pop();
                    keep();
                })
                .icon(Icon.UNDO));
    }

    private void keep() {
        Tint.of(mine);
        try {
            if (mine.size() == 0) Layer.drop(Tint.FILE);
            else Layer.put(Tint.FILE, mine.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
        rebuildWidgets();
    }

    private int at(double mx, double my) {
        int i = (int) Math.floor((my - TOP - 6) / HIGH);
        return mx < edge() + 5 || mx >= width - RIGHT - 5 || i < 0 || i >= groups.get(group).size() ? -1 : i;
    }

    @Override
    void middle(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my) {
        List<String> list = groups.get(group);
        for (int i = 0; i < list.size(); i++) {
            int y = y0 + 3 + i * HIGH;
            Tint t = all.get(list.get(i));
            if (t.id().equals(picked)) g.fill(x0, y, x1, y + HIGH - 1, Ui.picked());
            else if (i == at(mx, my) && !box.open()) g.fill(x0, y, x1, y + HIGH - 1, Ui.HOVER);
            g.fill(x0 + 5, y + 2, x0 + 45, y + HIGH - 3, 0xFF10131A);
            g.fill(x0 + 6, y + 3, x0 + 46 - 2, y + HIGH - 4, Ui.solid(t.now() & 0xFFFFFF));
            g.drawString(font, I18n.get("mce.editor.tint." + t.id()), x0 + 52, y + 6, own(t.id()) ? Ui.gold() : Ui.text());
            String hex = LookTake.hex(t.now());
            g.drawString(font, hex, x1 - 6 - font.width(hex), y + 6, Ui.muted());
        }
    }

    @Override
    void beside(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my) {
        if (picked.isEmpty()) return;
        Tint t = all.get(picked);
        g.drawString(font, Ui.fit(font, I18n.get("mce.editor.tint." + picked), x1 - x0), x0, y0 + 2, Ui.gold());
        g.fill(x0, y0 + 16, x1, y0 + 56, Ui.solid(t.now() & 0xFFFFFF));
        g.drawString(font, I18n.get("mce.editor.theme.was"), x0, y0 + 62, Ui.soft());
        g.fill(x0, y0 + 74, x1, y0 + 88, Ui.solid(t.usual & 0xFFFFFF));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        box.render(g, font, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (box.click(mx, my)) return true;
        int i = at(mx, my);
        if (i < 0) return super.mouseClicked(mx, my, button);
        String id = groups.get(group).get(i);
        pick(id);
        int y = Math.min(TOP + 6 + (i + 1) * HIGH, height - ColorBox.HEIGHT - 6);
        box.open(edge() + 60, y, all.get(id).now() & 0xFFFFFF, () -> undo.push(mine.deepCopy()), c -> {
            mine.addProperty(id, LookTake.hex(c));
            Tint.of(mine); // seen at once, written when the mouse is let go
        });
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return box.drag(mx, my) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        boolean was = box.release();
        if (box.open()) keep();
        return was || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (!box.type(c)) return super.charTyped(c, mods);
        keep();
        return true;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        return box.key(code) || super.keyPressed(code, scan, mods);
    }
}
