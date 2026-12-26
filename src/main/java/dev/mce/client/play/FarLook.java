package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.client.ui.Ui;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The picture of a radio, a phone or a mirror and where its parts are ({@code assets/mce/far/<name>.json}); a resource pack
 * can bring others (D105). What moves in it is drawn here, in dots of the picture.
 */
public final class FarLook {
    private static final Map<String, String> USUAL = Map.of("radio", "field", "phone", "slate", "mirror", "moth");
    private static final int WARM = 0xFFFFE2A0;

    public final int w, h;
    final JsonObject parts;
    public final String name;
    /** Of a mirror: from where to where the glass goes in each row. */
    final int[] from, to;

    private FarLook(String name, JsonObject parts) {
        this.name = name;
        this.parts = parts;
        w = parts.getAsJsonArray("size").get(0).getAsInt();
        h = parts.getAsJsonArray("size").get(1).getAsInt();
        from = new int[h];
        to = new int[h];
        if (parts.has("glass")) glass(parts.getAsJsonArray("glass"));
    }

    static FarLook of(String by, String look) {
        FarLook own = look.isEmpty() ? null : read(look);
        return own != null && own.parts.get("by").getAsString().equals(by) ? own : read(USUAL.get(by));
    }

    /** The usual one first, then the others by name. */
    public static List<FarLook> all(String by) {
        List<FarLook> out = new ArrayList<>();
        Minecraft.getInstance()
                .getResourceManager()
                .listResources(
                        "far",
                        id -> id.getNamespace().equals("mce") && id.getPath().endsWith(".json"))
                .keySet()
                .forEach(id -> {
                    FarLook l = read(id.getPath().substring(4, id.getPath().length() - 5));
                    if (l != null && l.parts.get("by").getAsString().equals(by)) out.add(l);
                });
        out.sort(Comparator.comparing((FarLook l) -> !l.name.equals(USUAL.get(by)))
                .thenComparing(l -> l.name));
        return out;
    }

    private static FarLook read(String name) {
        ResourceLocation id = ResourceLocation.tryBuild("mce", "far/" + name + ".json");
        if (id == null) return null;
        var found = Minecraft.getInstance().getResourceManager().getResource(id);
        if (found.isEmpty()) return null;
        try (var in = found.get().openAsReader()) {
            return new FarLook(name, JsonParser.parseReader(in).getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            return null; // a broken pack: the usual one is there
        }
    }

    private ResourceLocation picture(String more) {
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/far/" + name + more + ".png");
    }

    /** The glass is where the picture has nothing, from its middle to the frame. */
    private void glass(JsonArray middle) {
        int mx = middle.get(0).getAsInt(), my = middle.get(1).getAsInt();
        try (var in = Minecraft.getInstance().getResourceManager().open(picture(""));
                NativeImage image = NativeImage.read(in)) {
            for (int way : new int[] {-1, 1})
                for (int y = way < 0 ? my : my + 1; y >= 0 && y < h && free(image, mx, y); y += way) {
                    int a = mx, b = mx;
                    while (a > 0 && free(image, a - 1, y)) a--;
                    while (b < w - 1 && free(image, b + 1, y)) b++;
                    from[y] = a;
                    to[y] = b + 1;
                }
        } catch (IOException e) {
            throw new IllegalStateException("no picture for " + name, e);
        }
    }

    private static boolean free(NativeImage image, int x, int y) {
        return image.getPixelRGBA(x, y) >>> 24 < 128;
    }

    boolean glass(int x, int y) {
        return y >= 0 && y < h && x >= from[y] && x < to[y];
    }

    int[] part(String part) {
        JsonArray a = parts.getAsJsonArray(part);
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsInt();
        return out;
    }

    public void draw(GuiGraphics g, int x, int y) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(picture(""), x, y, 0, 0, w, h, w, h);
    }

    void shine(GuiGraphics g, int x, int y) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(picture("_shine"), x, y, 0, 0, w, h, w, h);
    }

    /** Light around it, as if it were the only one in the dark. */
    static void glow(GuiGraphics g, int cx, int cy, int r, int color, float alpha) {
        if (alpha <= 0.01f) return;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha);
        g.blit(
                ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/far/glow.png"),
                cx - r,
                cy - r,
                2 * r,
                2 * r,
                0,
                0,
                128,
                128,
                128,
                128);
        g.setColor(1, 1, 1, 1);
    }

    // --- the moving parts of a radio ---

    /** @param at where on the band, 0 to 1; {@code lit} how strong its light is */
    void needle(GuiGraphics g, int x, int y, double at, float lit) {
        if (parts.has("band")) {
            int[] b = part("band");
            int nx = x + b[0] + 7 + (int) Math.round(at * (b[2] - b[0] - 15)), top = y + b[1] + 2, end = y + b[3] - 2;
            for (int i = 5; i > 0; i--)
                g.fill(
                        Math.max(x + b[0] + 1, nx - i * 4),
                        top,
                        Math.min(x + b[2] - 1, nx + i * 4 + 1),
                        end,
                        Ui.fade(WARM, 0.05f * lit));
            g.fill(nx, top, nx + 1, end, 0xFFFF4632);
            g.fill(nx + 1, top, nx + 2, end, 0xFF96141A);
            return;
        }
        double[] d = {x + num("dial", 0), y + num("dial", 1), num("dial", 2), num("dial", 3)};
        double a = Mth.lerp(at, -d[3], d[3]);
        for (int i = 4; i < d[2]; i++) spot(g, d[0] + Math.sin(a) * i, d[1] - Math.cos(a) * i, 1, 0xFFC82020);
        for (int i = -1; i <= 1; i++)
            for (int k = -1; k <= 1; k++) spot(g, d[0] + i, d[1] + k, 1, i + k < 0 ? 0xFFFFE08A : 0xFF8A5018);
    }

    private double num(String part, int i) {
        return parts.getAsJsonArray(part).get(i).getAsDouble();
    }

    private static void spot(GuiGraphics g, double x, double y, int size, int color) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y);
        g.fill(a, b, a + size, b + size, color);
    }

    /** The mark on the knob goes round with the frequency. */
    void knob(GuiGraphics g, int x, int y, double turns, boolean over) {
        double cx = x + num("knob", 0) + 0.5, cy = y + num("knob", 1) + 0.5, r = num("knob", 2);
        double a = turns * Math.PI * 2;
        for (double i = r * 0.3; i < r - 4; i += 0.5)
            spot(g, cx + Math.sin(a) * i, cy - Math.cos(a) * i, 1, over ? 0xFFFFF2C8 : 0xFF341816);
        for (int i = 0; i < 12; i++) { // the rim, seen to turn
            double b = a + i * Math.PI / 6;
            spot(g, cx + Math.sin(b) * (r - 1.5), cy - Math.cos(b) * (r - 1.5), 1, 0x90200C08);
        }
    }

    boolean knob(double mx, double my) {
        return Math.hypot(mx - num("knob", 0), my - num("knob", 1)) < num("knob", 2) + 3;
    }

    void lamp(GuiGraphics g, int x, int y, int i, int color, float lit) {
        JsonArray a = parts.getAsJsonArray("lamps").get(i).getAsJsonArray();
        int cx = x + a.get(0).getAsInt(), cy = y + a.get(1).getAsInt();
        int c = Ui.mix(Ui.mix(color, 0xFF05070E, 0.72f), color, lit);
        g.fill(cx - 2, cy - 1, cx + 3, cy + 2, c);
        g.fill(cx - 1, cy - 2, cx + 2, cy + 3, c);
        g.fill(cx - 1, cy - 1, cx + 1, cy, Ui.mix(c, 0xFFFFFFFF, 0.2f + 0.4f * lit));
        if (lit > 0.5f) glow(g, cx, cy, 11, color, 0.5f * lit);
    }

    /** What is heard: noise, or somebody speaking. */
    void wave(GuiGraphics g, int x, int y, double time, double clear, double loud, int color) {
        if (!parts.has("wave")) return;
        int[] b = part("wave");
        wave(g, x + b[0] + 3, x + b[2] - 3, y + (b[1] + b[3]) / 2, (b[3] - b[1]) / 2 - 3, time, clear, loud, color);
    }

    static void wave(
            GuiGraphics g, int x0, int x1, int mid, int high, double time, double clear, double loud, int color) {
        int was = mid;
        for (int i = x0; i < x1; i++) {
            double t = (i - x0) / (double) (x1 - x0), round = Math.sin(t * Math.PI);
            double voice = Math.sin(t * 24 - time * 9) * (0.55 + 0.45 * Math.sin(time * 5.3)) * loud * round;
            int seed = i * 734287 + (int) (time * 14) * 912271;
            double noise = ((seed ^ seed >>> 11) * 1103515245 >>> 16 & 255) / 127.5 - 1;
            int now = mid + (int) Math.round(high * Mth.clamp(Mth.lerp(clear, noise * 0.6, voice), -1, 1));
            int up = Math.min(now, was), down = Math.max(now, was) + 1;
            g.fill(i, up - 1, i + 1, down + 1, Ui.fade(color, 0.25f));
            g.fill(i, up, i + 1, down, color);
            was = now;
        }
    }
}
