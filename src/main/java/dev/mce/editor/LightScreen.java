package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.runtime.stage.LightEntity;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** How a light in the air shines (D235). The world beside the window shows every change at once. */
final class LightScreen extends Screen {
    private static final int[] COLORS = {0xFFD9A0, 0xFF8A3C, 0xFF4A3A, 0xFF3CAC, 0x9A5CFF, 0x5C8CFF, 0x63E0D0, 0x7FD67A, 0xF4F0E6};
    private static final int W = 196, ROW = 17;

    private final EditorSession session;
    private final String at;
    private final LightEntity.Shine was;
    private final ColorBox palette = new ColorBox();
    private JsonObject now;
    private int x, y, colors, high;
    private boolean kept;

    LightScreen(EditorSession session, JsonObject light) {
        super(Component.translatable("block.mce.light"));
        this.session = session;
        at = light.get("at").getAsString();
        was = LightEntity.Shine.read(light.get("shine").getAsString());
        now = JsonParser.parseString(was.write()).getAsJsonObject();
    }

    private JsonObject lamp() {
        return now.getAsJsonObject("light");
    }

    private LightEntity here() {
        String[] t = at.split(" ");
        var pos = new BlockPos(Integer.parseInt(t[0]), Integer.parseInt(t[1]), Integer.parseInt(t[2]));
        return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof LightEntity l ? l : null;
    }

    private void show() {
        LightEntity l = here();
        if (l != null) l.show(LightEntity.Shine.read(now.toString()));
    }

    @Override
    protected void init() {
        session.listen(l -> {}, d -> {}, r -> {
            if (r.has("message")) minecraft.player.displayClientMessage(Component.literal(EditorText.result(r)), true);
        });
        boolean beam = lamp().has("cone");
        high = 22 + 4 * 18 + 24 + (beam ? 7 : 5) * ROW + 24 + 22;
        x = width - W - 8;
        y = Math.max(4, (height - high) / 2);
        int half = (W - 24) / 2, left = x + 10, right = left + half + 4, top = y + 22;
        List<ThingShelf.Thing> ready = Lamps.all();
        for (int i = 0; i < ready.size(); i++) {
            String id = ready.get(i).id();
            Component name = Component.translatable("mce.editor.light.kind." + id.substring(4));
            addRenderableWidget(new UiButton(name, i % 2 == 0 ? left : right, top + i / 2 * 18, half, 16, () -> {
                now.add("light", Lamps.of(id).getAsJsonObject("light"));
                changed();
            }));
        }
        top += 4 * 18 + 2;
        colors = top;
        top += 22;
        top = slider(top, "power", 0, 10, 0.1, 1);
        top = slider(top, "range", 1, 48, 1, 8);
        top = slider(top, "cone", 0, 170, 5, 0);
        if (beam) top = slider(top, "edge", 0, 1, 0.05, 0.35);
        top = slider(top, "haze", 0, 4, 0.1, 1);
        top = slider(top, "flicker", 0, 1, 0.05, 0);
        if (beam) {
            addRenderableWidget(new UiButton(Component.translatable("mce.editor.light.look"), left, top, half, 15, () -> aim(minecraft.player.getYRot(), minecraft.player.getXRot())));
            addRenderableWidget(new UiButton(Component.translatable("mce.editor.light.down"), right, top, half, 15, () -> aim(0, 90)));
            top += ROW;
        }
        boolean shadow = !lamp().has("shadow") || lamp().get("shadow").getAsBoolean();
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.light.shadow"), left, top + 2, half, 16, () -> {
                    lamp().addProperty("shadow", !shadow);
                    changed();
                }))
                .icon(shadow ? Icon.CHECK : Icon.CLOSED)
                .picked(shadow);
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.light.remove"), right, top + 2, half, 16, () -> end("")).icon(Icon.TRASH));
        top += 23;
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.save"), left, top, half, 17, () -> end(now.toString())).icon(Icon.SAVE).primary());
        addRenderableWidget(new UiButton(Component.translatable("gui.cancel"), right, top, half, 17, this::onClose));
        show();
    }

    private int slider(int top, String what, double low, double most, double step, double usual) {
        addRenderableWidget(new LightSlider(x + 10, top, W - 20, 14, lamp(), what, low, most, step, usual, () -> {
            boolean beam = lamp().has("cone");
            if (what.equals("cone") && beam != children().stream().anyMatch(c -> c instanceof LightSlider s && s.what.equals("edge"))) shape = true;
            show();
        }));
        return top + ROW;
    }

    /** A beam has more to set than a lamp: the window is built anew once the mouse is let go. */
    private boolean shape;

    private void aim(float yaw, float pitch) {
        now.addProperty("yaw", yaw);
        now.addProperty("pitch", pitch);
        show();
    }

    private void changed() {
        rebuildWidgets();
    }

    private void end(String text) {
        kept = true;
        session.request("light", at, text);
        minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        LightEntity l = here();
        if (!kept && l != null) l.show(was);
    }

    private int color(double mx, double my) {
        if (my < colors || my >= colors + 16) return -1;
        int i = (int) Math.floor((mx - x - 10) / 17.6);
        return i >= 0 && i <= COLORS.length ? i : -1;
    }

    private int tint() {
        return LightEntity.Shine.read(now.toString()).lamp().color();
    }

    private void paint(int rgb) {
        lamp().addProperty("color", ColorBox.hex(rgb));
        show();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (palette.open()) {
            if (palette.over(mx, my)) return palette.click(mx, my);
            palette.close();
            return true;
        }
        int i = color(mx, my);
        if (i < 0) return super.mouseClicked(mx, my, button);
        if (i < COLORS.length) paint(COLORS[i]);
        else palette.open(x - 138, Math.min(colors, height - ColorBox.HEIGHT - 4), tint(), () -> {}, this::paint);
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return palette.open() && palette.drag(mx, my) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        palette.release();
        boolean did = super.mouseReleased(mx, my, button);
        if (shape) {
            shape = false;
            changed();
        }
        return did;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        Ui.panel(g, x, y, x + W, y + high);
        g.drawString(font, title, x + 10, y + 8, Ui.gold());
        int now = tint();
        for (int i = 0; i <= COLORS.length; i++) {
            int cx = x + 10 + (int) (i * 17.6), color = i < COLORS.length ? COLORS[i] : now;
            boolean hot = color(mx, my) == i;
            g.fill(cx, colors, cx + 16, colors + 16, i < COLORS.length && color == now ? Ui.gold() : hot ? Ui.soft() : Ui.line());
            g.fill(cx + 1, colors + 1, cx + 15, colors + 15, 0xFF000000 | color);
            if (i == COLORS.length) Icon.PLUS.draw(g, cx + 3, colors + 3, 0xFF15161C);
        }
        for (var w : renderables) w.render(g, mx, my, partial);
        palette.render(g, font, mx, my);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
