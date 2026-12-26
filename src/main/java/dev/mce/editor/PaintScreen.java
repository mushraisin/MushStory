package dev.mce.editor;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.look.Layer;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

/** Paints a picture dot by dot (D197): wheel - nearer, right button - move, Ctrl+Z - back. */
final class PaintScreen extends Screen {
    private static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath("mce", "paint/sheet");
    private static final int TOP = 28, SIDE = 96, FOOT = 28;

    /** What the left button does. */
    enum Tool {
        PENCIL(Icon.PENCIL, GLFW.GLFW_KEY_B),
        RUBBER(Icon.CROSS, GLFW.GLFW_KEY_E),
        FILL(Icon.PUT, GLFW.GLFW_KEY_F),
        TAKE(Icon.SEARCH, GLFW.GLFW_KEY_I);

        final Icon icon;
        final int key;

        Tool(Icon icon, int key) {
            this.icon = icon;
            this.key = key;
        }

        String words() {
            return I18n.get("mce.editor.paint." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private final ThemePictures back;
    private final ResourceLocation what;
    private final PaintColors colors;
    private final Deque<int[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private NativeImage image;
    private DynamicTexture sheet;
    private Tool tool = Tool.PENCIL;
    private int wide = 1;
    private boolean mirror, dirty, asked, painting;
    private float zoom;
    private double left, top;
    private int lastX, lastY;
    private String message = "";

    PaintScreen(ThemePictures back, ResourceLocation what) {
        super(Component.translatable("mce.editor.theme.paint"));
        this.back = back;
        this.what = what;
        try {
            image = NativeImage.read(Layer.now(what));
        } catch (IOException e) {
            image = new NativeImage(16, 16, true);
            message = "! " + e.getMessage();
        }
        colors = new PaintColors(image, SIDE, TOP + 134, this::remember, () -> sheet.upload());
    }

    // --- window ---

    @Override
    protected void init() {
        if (sheet == null) {
            sheet = new DynamicTexture(image);
            minecraft.getTextureManager().register(SHEET, sheet);
        }
        if (zoom == 0) fit();
        int x = 10, y = TOP + 6;
        for (Tool t : Tool.values()) {
            addRenderableWidget(new UiButton(Component.literal(t.words()), x, y, SIDE - 14, 16, () -> {
                        tool = t;
                        rebuildWidgets();
                    })
                    .icon(t.icon)
                    .picked(t == tool));
            y += 18;
        }
        for (int i = 1; i <= 4; i++) {
            int w = i;
            addRenderableWidget(new UiButton(Component.literal("" + i), x + (i - 1) * 21, y + 12, 19, 16, () -> {
                        wide = w;
                        rebuildWidgets();
                    })
                    .picked(i == wide));
        }
        addRenderableWidget(new UiButton(
                        Component.translatable("mce.editor.paint.mirror"), x, y + 32, SIDE - 14, 16, () -> {
                            mirror = !mirror;
                            rebuildWidgets();
                        })
                .icon(Icon.MIRROR)
                .picked(mirror));
        int bw = font.width(I18n.get("gui.back")) + 30, sw = font.width(I18n.get("mce.editor.save")) + 30;
        foot(width - 8 - bw, bw, "gui.back", Icon.BACK, this::onClose);
        foot(width - 12 - bw - sw, sw, "mce.editor.save", Icon.SAVE, this::save).primary();
    }

    private UiButton foot(int x, int w, String key, Icon icon, Runnable does) {
        return addRenderableWidget(new UiButton(Component.translatable(key), x, height - 23, w, 18, does).icon(icon));
    }

    private void fit() {
        float room = Math.min((width - SIDE - 24f) / image.getWidth(), (height - TOP - FOOT - 12f) / image.getHeight());
        zoom = room >= 1 ? (float) Math.floor(room) : room;
        left = SIDE + 8 + (width - SIDE - 16 - image.getWidth() * zoom) / 2.0;
        top = TOP + (height - TOP - FOOT - image.getHeight() * zoom) / 2.0;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.backdrop(g, width, height);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        String at = what.getPath().replaceFirst("^textures/", "").replaceFirst("/[^/]*$", "");
        String title = I18n.get("mce.editor.theme.paint") + ": " + ThemeScreen.name(at) + " - ";
        Deco.title(g, font, title + ThemePictures.file(what.toString()), 10, 9);
        Ui.panel(g, 6, TOP, SIDE, height - FOOT);
        Ui.panel(g, SIDE + 4, TOP, width - 6, height - FOOT);
        g.enableScissor(SIDE + 6, TOP + 2, width - 8, height - FOOT - 2);
        int w = Math.round(image.getWidth() * zoom), h = Math.round(image.getHeight() * zoom);
        int x0 = (int) Math.round(left), y0 = (int) Math.round(top);
        for (int y = Math.max(0, (TOP - y0) / 8); y * 8 < h && y0 + y * 8 < height; y++) // what is see-through
            for (int x = Math.max(0, (SIDE - x0) / 8); x * 8 < w && x0 + x * 8 < width; x++)
                g.fill(
                        x0 + x * 8,
                        y0 + y * 8,
                        x0 + Math.min(w, x * 8 + 8),
                        y0 + Math.min(h, y * 8 + 8),
                        (x + y) % 2 == 0 ? 0xFF20242E : 0xFF2A2F3C);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(SHEET, x0, y0, w, h, 0, 0, image.getWidth(), image.getHeight(), image.getWidth(), image.getHeight());
        if (zoom >= 8) {
            for (int x = 0; x <= image.getWidth(); x++) g.fill(x0 + Math.round(x * zoom), y0, x0 + Math.round(x * zoom) + 1, y0 + h, 0x28FFFFFF);
            for (int y = 0; y <= image.getHeight(); y++) g.fill(x0, y0 + Math.round(y * zoom), x0 + w, y0 + Math.round(y * zoom) + 1, 0x28FFFFFF);
        }
        if (mirror) g.fill(x0 + w / 2, y0, x0 + w / 2 + 1, y0 + h, Ui.fade(Ui.gold(), 0.6f));
        if (inside(mx, my) && !colors.box.open()) brush(g, mx, my, x0, y0);
        g.disableScissor();
        colors.render(g, font, mx, my, height - FOOT);
        g.drawString(font, I18n.get("mce.editor.paint.wide"), 11, TOP + 80, Ui.soft());
        for (var r : renderables) r.render(g, mx, my, partial);
        String told = !message.isEmpty()
                ? message
                : I18n.get(colors.at(mx, my, height - FOOT) >= 0 ? "mce.editor.paint.swatch" : "mce.editor.paint.hint");
        g.drawString(font, Ui.fit(font, told, width - 210), 10, height - 18, message.startsWith("!") ? Ui.red() : Ui.soft());
        colors.box.render(g, font, mx, my);
    }

    private void brush(GuiGraphics g, int mx, int my, int x0, int y0) {
        int px = dotX(mx), py = dotY(my), n = tool == Tool.PENCIL || tool == Tool.RUBBER ? wide : 1;
        int ax = x0 + Math.round((px - n / 2) * zoom), ay = y0 + Math.round((py - n / 2) * zoom);
        Ui.frame(g, ax, ay, ax + Math.max(2, Math.round(n * zoom)), ay + Math.max(2, Math.round(n * zoom)), Ui.gold());
    }

    private boolean inside(double mx, double my) {
        return mx > SIDE + 5 && my > TOP + 1 && mx < width - 8 && my < height - FOOT - 2;
    }

    private int dotX(double mx) {
        return (int) Math.floor((mx - Math.round(left)) / zoom);
    }

    private int dotY(double my) {
        return (int) Math.floor((my - Math.round(top)) / zoom);
    }

    // --- painting ---

    private void remember() {
        if (tool != Tool.RUBBER) colors.keep();
        undo.push(image.getPixelsRGBA());
        while (undo.size() > 60) undo.removeLast();
        redo.clear();
        dirty = true;
        asked = false;
        message = "";
    }

    private void back(Deque<int[]> from, Deque<int[]> to) {
        if (from.isEmpty()) return;
        to.push(image.getPixelsRGBA());
        int[] was = from.pop();
        for (int i = 0; i < was.length; i++) image.setPixelRGBA(i % image.getWidth(), i / image.getWidth(), was[i]);
        dirty = true;
        colors.look();
        sheet.upload();
    }

    private void dot(int x, int y) {
        if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight()) return;
        image.setPixelRGBA(x, y, tool == Tool.RUBBER ? 0 : PaintColors.swap(colors.now));
    }

    private void dab(int x, int y) {
        for (int i = 0; i < wide; i++)
            for (int k = 0; k < wide; k++) {
                int px = x - wide / 2 + i, py = y - wide / 2 + k;
                dot(px, py);
                if (mirror) dot(image.getWidth() - 1 - px, py);
            }
    }

    /** From the last place to this one, so a quick hand leaves no holes. */
    private void line(int x, int y) {
        int n = Math.max(1, Math.max(Math.abs(x - lastX), Math.abs(y - lastY)));
        for (int i = 0; i <= n; i++) dab(lastX + Math.round((x - lastX) * i / (float) n), lastY + Math.round((y - lastY) * i / (float) n));
        lastX = x;
        lastY = y;
        sheet.upload();
    }

    /** All dots of the same colour that touch each other. */
    private void fill(int x, int y) {
        int w = image.getWidth(), h = image.getHeight(), old = image.getPixelRGBA(x, y), now = PaintColors.swap(colors.now);
        if (old == now) return;
        remember();
        Deque<Integer> next = new ArrayDeque<>(List.of(y * w + x));
        while (!next.isEmpty()) {
            int i = next.pop(), px = i % w, py = i / w;
            if (image.getPixelRGBA(px, py) != old) continue;
            image.setPixelRGBA(px, py, now);
            if (px > 0) next.push(i - 1);
            if (px < w - 1) next.push(i + 1);
            if (py > 0) next.push(i - w);
            if (py < h - 1) next.push(i + w);
        }
        sheet.upload();
    }

    private void start(double mx, double my, boolean take) {
        int x = dotX(mx), y = dotY(my);
        boolean on = x >= 0 && y >= 0 && x < image.getWidth() && y < image.getHeight();
        if (take || tool == Tool.TAKE) {
            if (on && image.getPixelRGBA(x, y) >>> 24 != 0) colors.now = PaintColors.swap(image.getPixelRGBA(x, y));
            return;
        }
        if (tool == Tool.FILL) {
            if (on) fill(x, y);
            return;
        }
        remember();
        painting = true;
        lastX = x;
        lastY = y;
        line(x, y);
    }

    private void save() {
        try {
            back.painted(what, image.asByteArray());
            dirty = false;
            message = I18n.get("mce.editor.menu.saved");
            colors.look();
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
    }

    // --- hands ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (colors.box.click(mx, my)) return true;
        if (button == 0 && inside(mx, my)) {
            start(mx, my, hasAltDown());
            return true;
        }
        if (colors.click(mx, my, button, height - FOOT)) return true;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (colors.box.drag(mx, my)) return true;
        if (button == 0 && painting) {
            line(dotX(mx), dotY(my));
            return true;
        }
        if (button != 0 && inside(mx, my)) {
            left += dx;
            top += dy;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        boolean was = painting;
        painting = false;
        return colors.box.release() || was || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (!inside(mx, my) || dy == 0) return false;
        float was = zoom, next = dy > 0 ? zoom * 1.5f : zoom / 1.5f;
        zoom = Math.clamp(next > 1 ? Math.round(next) : next, 0.25f, 40);
        if (zoom == was && dy > 0) zoom = was + 1;
        left = mx - (mx - left) * zoom / was; // what is under the mouse stays there
        top = my - (my - top) * zoom / was;
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return colors.box.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (colors.box.key(code)) return true;
        if (hasControlDown() && code == GLFW.GLFW_KEY_Z) {
            if (hasShiftDown()) back(redo, undo);
            else back(undo, redo);
            return true;
        }
        if (hasControlDown() && code == GLFW.GLFW_KEY_Y) {
            back(redo, undo);
            return true;
        }
        if (hasControlDown() && code == GLFW.GLFW_KEY_S) {
            save();
            return true;
        }
        var t = Arrays.stream(Tool.values()).filter(k -> k.key == code).findFirst();
        if (t.isEmpty() || hasControlDown()) return super.keyPressed(code, scan, mods);
        tool = t.get();
        rebuildWidgets();
        return true;
    }

    @Override
    public void onClose() {
        if (dirty && !asked) {
            asked = true;
            message = "! " + I18n.get("mce.editor.paint.unsaved");
            return;
        }
        minecraft.getTextureManager().release(SHEET); // the picture goes with it
        minecraft.setScreen(back);
    }
}
