package dev.mce.editor;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.look.Layer;
import dev.mce.client.look.Raster;
import dev.mce.client.look.Recolor;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** The pictures of a mechanic: painted here or in another program, taken from a file, or all of them in another colour. */
final class ThemePictures extends ThemeScreen {
    private static final int CELL = 56, STEP = CELL + 6;

    /** Wide and high, and when the file was changed. */
    private record Size(int w, int h) {}

    private final Map<ResourceLocation, Size> sizes = new HashMap<>();
    /** Open in another program: looked at now and then. */
    private final Map<ResourceLocation, Long> watched = new HashMap<>();
    /** What was there before a change; null: the usual one. */
    private final Deque<Map<ResourceLocation, byte[]>> undo = new ArrayDeque<>();

    private Recolor tone = Recolor.NONE;
    private int held = -1, first, age;

    ThemePictures(Screen back) {
        super(back);
        var all = Layer.pictures();
        for (String g : sorted(all.keySet())) groups.put(g, all.get(g).stream().map(ResourceLocation::toString).toList());
    }

    private static ResourceLocation id(String s) {
        return ResourceLocation.parse(s);
    }

    private List<ResourceLocation> chosen() {
        return picked.isEmpty()
                ? groups.getOrDefault(group, List.of()).stream().map(ThemePictures::id).toList()
                : List.of(id(picked));
    }

    @Override
    boolean own(String what) {
        return Layer.has(id(what));
    }

    @Override
    void turned() {
        first = 0;
        tone = Recolor.NONE;
    }

    @Override
    void pick(String what) {
        tone = Recolor.NONE;
        super.pick(what);
    }

    // --- what can be done ---

    @Override
    void side(int x, int y, int w) {
        int by = height - FOOT - 24;
        boolean one = !picked.isEmpty(), own = chosen().stream().anyMatch(Layer::has);
        if (own) button(x, by, w, "usual", Icon.LOOP, this::usual);
        if (!undo.isEmpty()) button(x, by - 20, w, "undo", Icon.UNDO, this::undo);
        if (!one) return;
        int top = y + 96;
        button(x, top, w, "paint", Icon.PENCIL, () -> minecraft.setScreen(new PaintScreen(this, id(picked)))).primary();
        button(x, top + 20, w, "take", Icon.FOLDER, () -> FileWindow.ask(
                "mce.editor.theme.take", picked, LookTake.PICTURES, l -> take(l.get(0)), () -> {}));
        button(x, top + 40, w, "outside", Icon.OPEN, this::outside);
    }

    private UiButton button(int x, int y, int w, String id, Icon icon, Runnable does) {
        return addRenderableWidget(
                new UiButton(Component.translatable("mce.editor.theme." + id), x + 8, y, w, 18, does).icon(icon));
    }

    /** Before a change; what was there can be taken back. */
    private void remember(List<ResourceLocation> what) {
        Map<ResourceLocation, byte[]> was = new LinkedHashMap<>();
        for (ResourceLocation r : what) {
            try {
                was.put(r, Layer.has(r) ? Files.readAllBytes(Layer.file(r)) : null);
            } catch (IOException e) {
                was.put(r, null);
            }
        }
        undo.push(was);
        while (undo.size() > 20) undo.removeLast();
    }

    /** @param png null for the usual one */
    void put(ResourceLocation r, byte[] png) {
        try {
            if (png == null) Layer.drop(r);
            else Layer.put(r, png);
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
        fresh(r);
    }

    private void fresh(ResourceLocation r) {
        sizes.remove(r);
        Layer.show(r);
        stale(); // some windows keep what they have read of a picture
    }

    /** From the painter. */
    void painted(ResourceLocation r, byte[] png) {
        remember(List.of(r));
        put(r, png);
        message = I18n.get("mce.editor.menu.saved");
    }

    private void undo() {
        undo.pop().forEach(this::put);
        tone = Recolor.NONE;
        rebuildWidgets();
    }

    private void usual() {
        List<ResourceLocation> all = chosen().stream().filter(Layer::has).toList();
        remember(all);
        all.forEach(r -> put(r, null));
        rebuildWidgets();
    }

    private void take(Path from) {
        try {
            byte[] b = Files.readAllBytes(from);
            byte[] png;
            try (NativeImage image = Raster.image(b)) {
                png = image.asByteArray();
            }
            painted(id(picked), png);
        } catch (IOException | RuntimeException e) {
            message = "! " + I18n.get("mce.editor.menu.bad_file");
        }
        rebuildWidgets();
    }

    /** Opens the picture in the program the computer has for it, and shows it here whenever it is saved there. */
    private void outside() {
        ResourceLocation r = id(picked);
        try {
            if (!Layer.has(r)) painted(r, Layer.usual(r));
            Path file = Layer.file(r);
            watched.put(r, Files.getLastModifiedTime(file).toMillis());
            Util.getPlatform().openFile(file.toFile());
            message = I18n.get("mce.editor.theme.watched");
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
        rebuildWidgets();
    }

    @Override
    public void tick() {
        if (++age % 10 != 0) return;
        watched.replaceAll((r, was) -> {
            try {
                long now = Files.getLastModifiedTime(Layer.file(r)).toMillis();
                if (now != was) fresh(r);
                return now;
            } catch (IOException e) {
                return was; // the other program is just writing it
            }
        });
    }

    @Override
    public void onFilesDrop(List<Path> all) {
        if (!all.isEmpty() && !picked.isEmpty()) take(all.get(0));
    }

    // --- another colour ---

    private static final String[] TONES = {"turn", "rich", "light"};

    private float part(int i) {
        return switch (i) {
            case 0 -> tone.turn() / 360 + 0.5f;
            case 1 -> tone.rich() / 2;
            default -> tone.light() / 2;
        };
    }

    private int slidesTop() {
        return picked.isEmpty() ? TOP + 48 : TOP + 174;
    }

    private void slide(double mx) {
        int x0 = width - RIGHT + 10, x1 = width - 18;
        float p = (float) Math.clamp((mx - x0) / (x1 - x0), 0, 1);
        if (Math.abs(p - 0.5f) < 0.03f) p = 0.5f;
        tone = switch (held) {
            case 0 -> new Recolor((p - 0.5f) * 360, tone.rich(), tone.light());
            case 1 -> new Recolor(tone.turn(), p * 2, tone.light());
            default -> new Recolor(tone.turn(), tone.rich(), p * 2);
        };
    }

    /** Written when the slider is let go, always from what was there before the first of them was moved. */
    private Map<ResourceLocation, byte[]> from = Map.of();

    private void recolor() {
        List<ResourceLocation> all = chosen();
        if (!from.keySet().equals(java.util.Set.copyOf(all))) {
            remember(all);
            from = new HashMap<>();
            for (ResourceLocation r : all) {
                try {
                    from.put(r, Layer.now(r));
                } catch (IOException e) {
                    message = "! " + e.getMessage();
                }
            }
        }
        from.forEach((r, png) -> {
            try {
                put(r, tone.of(png));
            } catch (IOException e) {
                message = "! " + e.getMessage();
            }
        });
        rebuildWidgets();
    }

    // --- pictures ---

    private Size size(ResourceLocation r) {
        return sizes.computeIfAbsent(r, k -> {
            try {
                byte[] b = Layer.now(r);
                if (b == null) return new Size(16, 16);
                var in = new java.io.DataInputStream(new ByteArrayInputStream(b, 16, 8));
                return new Size(in.readInt(), in.readInt());
            } catch (IOException e) {
                return new Size(16, 16);
            }
        });
    }

    private void picture(GuiGraphics g, ResourceLocation r, int x, int y, int room) {
        for (int i = 0; i < room; i += 8)
            for (int k = 0; k < room; k += 8)
                g.fill(x + i, y + k, Math.min(x + i + 8, x + room), Math.min(y + k + 8, y + room), (i + k) / 8 % 2 == 0 ? 0xFF20242E : 0xFF2A2F3C);
        Size s = size(r);
        float k = Math.min(room / (float) s.w, room / (float) s.h);
        if (k > 1) k = (float) Math.floor(k); // whole dots
        int w = Math.max(1, Math.round(s.w * k)), h = Math.max(1, Math.round(s.h * k));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(r, x + (room - w) / 2, y + (room - h) / 2, w, h, 0, 0, s.w, s.h, s.w, s.h);
    }

    private int columns() {
        return Math.max(1, (width - RIGHT - edge() - 16) / STEP);
    }

    private int at(double mx, double my) {
        int x = (int) Math.floor((mx - edge() - 10) / STEP), y = (int) Math.floor((my - TOP - 7) / (STEP + 9));
        if (x < 0 || x >= columns() || y < 0 || mx >= width - RIGHT - 4 || my >= height - FOOT) return -1;
        int i = (y + first) * columns() + x;
        return i < groups.getOrDefault(group, List.of()).size() ? i : -1;
    }

    static String file(String id) {
        return id.substring(id.lastIndexOf('/') + 1).replace(".png", "").replace('_', ' ');
    }

    @Override
    void middle(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my) {
        List<String> all = groups.getOrDefault(group, List.of());
        int over = at(mx, my);
        g.enableScissor(x0, y0, x1, y1);
        for (int i = first * columns(); i < all.size(); i++) {
            int k = i - first * columns(), x = edge() + 10 + k % columns() * STEP, y = TOP + 7 + k / columns() * (STEP + 9);
            if (y > y1) break;
            String s = all.get(i);
            picture(g, id(s), x, y, CELL);
            boolean on = s.equals(picked);
            if (on || i == over) Ui.frame(g, x - 1, y - 1, x + CELL + 1, y + CELL + 1, on ? Ui.gold() : Ui.soft());
            Ui.centered(g, font, Ui.fit(font, file(s), STEP - 2), x + CELL / 2f, y + CELL + 3, own(s) ? Ui.gold() : Ui.soft());
        }
        g.disableScissor();
    }

    @Override
    void beside(GuiGraphics g, int x0, int y0, int x1, int y1, int mx, int my) {
        if (picked.isEmpty()) {
            Ui.note(g, font, I18n.get("mce.editor.theme.all", name(group)), x0, y0, x1 - x0);
        } else {
            ResourceLocation r = id(picked);
            picture(g, r, x0 + (x1 - x0 - 72) / 2, y0, 72);
            Size s = size(r);
            Ui.centered(g, font, Ui.fit(font, file(picked) + " " + s.w + "x" + s.h, x1 - x0), (x0 + x1) / 2f, y0 + 77, Ui.soft());
        }
        int y = slidesTop();
        for (int i = 0; i < TONES.length; i++, y += 22) {
            g.drawString(font, I18n.get("mce.editor.theme." + TONES[i]), x0, y, Ui.text());
            Ui.inset(g, x0, y + 11, x1, y + 16);
            int at = Math.round(x0 + part(i) * (x1 - x0));
            g.fill((x0 + x1) / 2, y + 10, (x0 + x1) / 2 + 1, y + 17, Ui.muted());
            g.fill(at - 1, y + 9, at + 2, y + 18, held == i ? Ui.gold() : Ui.text());
        }
    }

    // --- mouse ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my), y = slidesTop();
        if (mx > width - RIGHT && my >= y + 6 && my < y + 22 * TONES.length) {
            held = (int) (my - y) / 22;
            slide(mx);
            return true;
        }
        if (i >= 0) {
            String s = groups.get(group).get(i);
            from = Map.of();
            pick(s.equals(picked) ? "" : s);
            return true;
        }
        from = Map.of();
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (held < 0) return super.mouseDragged(mx, my, button, dx, dy);
        slide(mx);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (held < 0) return super.mouseReleased(mx, my, button);
        held = -1;
        recolor();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (super.mouseScrolled(mx, my, dx, dy)) return true;
        int rows = (groups.getOrDefault(group, List.of()).size() + columns() - 1) / columns();
        first = Math.clamp(first - (int) Math.signum(dy), 0, Math.max(0, rows - 2));
        return true;
    }
}
