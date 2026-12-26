package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Paints a {@link Glass}: memories are seen through it in the colour of their kind (D109). */
final class GlassPaint {
    /** What is in one piece. */
    static final class Piece {
        /** The memory as it was seen; null when there is no picture of it. */
        NativeImage picture;

        /** Whose piece it is. */
        Object of;

        int color;
        /** From 0 to 1: the light goes over it from its middle. */
        float filled;
        /** An old memory lets less light through. */
        float fresh = 1;
    }

    final Glass glass;
    /** By {@code skill * 3 + piece}. */
    final Piece[] pieces;
    /** How much each skill is looked at, 0 to 1. */
    final float[] near;

    private final GlassLead metal;
    private final int[] empty;
    private final int[][] box;
    private boolean dirty = true;
    private final NativeImage image;
    private final DynamicTexture texture;
    private final ResourceLocation id;

    GlassPaint(Glass glass, int skills) {
        this.glass = glass;
        pieces = new Piece[skills * 3];
        near = new float[skills];
        box = new int[skills * 3][];
        empty = new int[glass.w * glass.h];
        image = new NativeImage(glass.w, glass.h, true);
        texture = new DynamicTexture(image);
        id = Minecraft.getInstance().getTextureManager().register("mce_glass", texture);
        for (int y = 0; y < glass.h; y++)
            for (int x = 0; x < glass.w; x++) {
                int c = glass.here(x, y);
                if (c < 0 || c >= Glass.MIDDLE) continue;
                int[] b = box[c] == null ? box[c] = new int[] {x, y, x, y} : box[c];
                b[0] = Math.min(b[0], x);
                b[1] = Math.min(b[1], y);
                b[2] = Math.max(b[2], x + 1);
                b[3] = Math.max(b[3], y + 1);
            }
        metal = new GlassLead(glass, glass.h / (glass.look.equals("wing") ? 330.0 : 250));
        bare();
    }

    void close() {
        texture.close();
    }

    // --- without memories ---

    private static NativeImage block(String name) {
        var at = ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png");
        try (var in = Minecraft.getInstance().getResourceManager().open(at)) {
            return NativeImage.read(in);
        } catch (IOException e) {
            return new NativeImage(16, 16, true);
        }
    }

    private void bare() {
        boolean jug = glass.look.equals("jug"), window = glass.look.equals("window");
        try (NativeImage frame = block(jug ? "light_blue_terracotta" : "deepslate_bricks");
                NativeImage body = block("terracotta")) {
            for (int y = 0; y < glass.h; y++)
                for (int x = 0; x < glass.w; x++) {
                    int i = y * glass.w + x, c = glass.cell[i];
                    if (c == Glass.OUT) continue;
                    double wave = Math.floor((0.5 + 0.5 * Math.sin((x * 0.5 + y) * 0.12 + c * 1.7)) * 3) / 3;
                    int color;
                    if (c == Glass.FRAME)
                        color = shade(rgb(frame.getPixelRGBA(x % 16, y % 16)), jug ? round(x, y) : ring(i, x, y));
                    else if (jug) color = shade(rgb(body.getPixelRGBA(x % 16, y % 16)), round(x, y) * 0.62);
                    else if (c == Glass.MIDDLE) color = add(0xC8E2FF, (int) (wave * 14));
                    else if (c >= Glass.EDGE) color = add(0x1E3A70, (int) (wave * 16));
                    else color = add(window ? 0x16213F : 0x122448, (int) (wave * 14));
                    empty[i] = 0xFF000000 | color;
                }
        }
    }

    /** The stone of the window is lit from above and is deeper at the glass. */
    private double ring(int i, int x, int y) {
        double r = glass.out[i], up = (glass.oy - y) / Math.max(1, Math.hypot(x - glass.ox, y - glass.oy));
        boolean rim = r > 1.12;
        return (rim ? 0.75 : 1.02) + (rim ? 0.3 : -0.22) * up;
    }

    /** The jug is round: darker at both sides, a light streak on its left. */
    private double round(int x, int y) {
        int a = x, b = x;
        while (glass.here(a - 1, y) != Glass.OUT) a--;
        while (glass.here(b + 1, y) != Glass.OUT) b++;
        double k = (x - a + 0.5) / (b - a + 1);
        double light = 0.42 + 0.78 * Math.sin(Math.PI * Math.pow(k, 0.8));
        return k > 0.2 && k < 0.26 ? light + 0.35 : light;
    }

    // --- with them ---

    /** @return what the piece shows at this dot, without the light */
    private int seen(int piece, int x, int y) {
        Piece p = pieces[piece];
        int[] b = box[piece];
        double l;
        int own = p.color;
        if (p.picture == null)
            l = 0.45 + 0.3 * Math.sin((x * 0.6 + y) * 0.14 + piece) + 0.14 * Math.sin(x * 0.31 - y * 0.2);
        else {
            int pw = p.picture.getWidth(), ph = p.picture.getHeight();
            double k = Math.max((b[2] - b[0]) / (double) pw, (b[3] - b[1]) / (double) ph);
            int px = Mth.clamp((int) ((x - (b[0] + b[2]) / 2.0) / k + pw / 2.0), 0, pw - 1),
                    py = Mth.clamp((int) ((y - (b[1] + b[3]) / 2.0) / k + ph / 2.0), 0, ph - 1);
            own = rgb(p.picture.getPixelRGBA(px, py));
            l = light(own);
            l = 0.2 + 0.78 * Math.pow(l, 0.72);
        }
        l += ((x % 2) * 2 + (y % 2) * 3) % 4 / 4.0 * 0.07;
        l = Math.floor(l * 7) / 7;
        int glow = tone(p.color, l);
        return mix(glow, own, p.picture == null ? 0 : 0.2);
    }

    private static double light(int c) {
        return ((c >> 16 & 255) * 0.3 + (c >> 8 & 255) * 0.59 + (c & 255) * 0.11) / 255;
    }

    /** Five tones of a colour: the dark ones are colder, the light ones warmer. */
    static int tone(int c, double l) {
        l = Mth.clamp(l, 0, 1);
        int low = mix(shade(c, 0.34), 0x1A1050, 0.35), high = mix(c, 0xFFFBE8, 0.78);
        return l < 0.5 ? mix(low, c, l * 2) : mix(c, high, l * 2 - 1);
    }

    /** Puts a memory into a piece, or takes it out. */
    void put(int piece, Piece p) {
        dirty |= p != null || pieces[piece] != null;
        pieces[piece] = p;
    }

    /** @param skill is looked at, or -1 */
    void step(int skill, float dt) {
        for (int s = 0; s < near.length; s++) {
            float to = s == skill ? 1 : 0, was = near[s];
            near[s] = Math.abs(to - was) < 0.02f ? to : was + (to - was) * (1 - (float) Math.exp(-dt * 10));
            dirty |= near[s] != was;
        }
        for (Piece p : pieces) {
            if (p == null || p.filled >= 1) continue;
            p.filled = Math.min(1, p.filled + dt * 1.3f);
            dirty = true;
        }
        if (dirty) paint();
        dirty = false;
    }

    /** Only when something in it is another: what moves all the time is done by the shader. */
    private void paint() {
        boolean jug = glass.look.equals("jug");
        int w = glass.w;
        double[][] middles = new double[pieces.length][];
        for (int i = 0; i < pieces.length; i++)
            if (pieces[i] != null && pieces[i].filled < 1) middles[i] = glass.middle(i);
        for (int y = 0; y < glass.h; y++)
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = glass.cell[i];
                if (c == Glass.OUT) continue;
                int skill = glass.skill(x, y);
                float look = skill < 0 ? 0 : near[skill];
                if (metal.metal[i] != 0) {
                    int m = mix(metal.metal[i], 0xCFE4FF, look * 0.35);
                    image.setPixelRGBA(x, y, abgr(shade(m, 0.8 + 0.35 * (1 - 0.6 * glass.out[i]))));
                    continue;
                }
                int color = empty[i];
                double shines = (1.3 - 0.42 * glass.out[i]);
                Piece p = c >= 0 && c < Glass.MIDDLE ? pieces[c] : null;
                boolean lit = false;
                if (p != null) {
                    lit = true;
                    if (p.filled < 1) {
                        double[] m = middles[c];
                        double d =
                                Math.hypot(x - m[0], y - m[1]) / (box[c][2] - box[c][0] + box[c][3] - box[c][1]) * 1.6;
                        lit = d < p.filled;
                        if (lit && d > p.filled - 0.09) color = tone(p.color, 1);
                        else if (lit) color = seen(c, x, y);
                    } else color = seen(c, x, y);
                }
                if (lit && p.fresh < 1) color = mix(color, empty[i], (1 - p.fresh) * 0.85);
                if (lit) color = shade(color, shines);
                float edge = metal.shade[i]; // the metal throws a shadow, the other side of the glass shines
                if (edge > 0) color = shade(color, 1 - 0.55 * edge);
                else if (edge < 0)
                    color = mix(color, lit ? 0xFFFFFF : jug ? 0xE8C48A : 0x7FAAF0, -edge * (lit ? 0.5 : 0.34));
                color = add(color, (int) (look * (lit ? 16 : 26)));
                // a pane with a memory is a little clear: so the shader knows it
                image.setPixelRGBA(x, y, lit ? abgr(color) & 0xFFFFFF | 0xF8000000 : abgr(color));
            }
        texture.upload();
    }

    /** The light in it breathes, and a glint goes over it now and then. */
    void draw(GuiGraphics g, int x, int y, float alpha) {
        var shader = Minecraft.getInstance().gameRenderer.getShader("mce:wing");
        if (shader == null) return;
        g.flush();
        double t = net.minecraft.Util.getMillis() % 700_000 / 1000.0;
        shader.safeGetUniform("Size").set((float) glass.w, (float) glass.h);
        shader.safeGetUniform("Shine").set(0.94f + 0.06f * (float) Math.sin(t * 1.4));
        shader.safeGetUniform("Sweep").set((float) (t % 7 * 160 - 200));
        shader.safeGetUniform("Shown").set(alpha);
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, id);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        var at = g.pose().last().pose();
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(at, x, y + glass.h, 0).setUv(0, 1).setColor(-1);
        b.addVertex(at, x + glass.w, y + glass.h, 0).setUv(1, 1).setColor(-1);
        b.addVertex(at, x + glass.w, y, 0).setUv(1, 0).setColor(-1);
        b.addVertex(at, x, y, 0).setUv(0, 0).setColor(-1);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    // --- colours, without alpha ---

    static int rgb(int abgr) {
        return (abgr & 255) << 16 | abgr & 0xFF00 | abgr >> 16 & 255;
    }

    private static int abgr(int rgb) {
        return 0xFF000000 | rgb(rgb);
    }

    static int shade(int c, double k) {
        return part(c, 16, k) << 16 | part(c, 8, k) << 8 | part(c, 0, k);
    }

    private static int part(int c, int at, double k) {
        return Mth.clamp((int) ((c >> at & 255) * k), 0, 255);
    }

    static int add(int c, int much) {
        return Mth.clamp((c >> 16 & 255) + much, 0, 255) << 16
                | Mth.clamp((c >> 8 & 255) + much, 0, 255) << 8
                | Mth.clamp((c & 255) + much, 0, 255);
    }

    static int mix(int a, int b, double k) {
        int out = 0;
        for (int at : new int[] {16, 8, 0}) {
            int x = a >> at & 255, y = b >> at & 255;
            out |= Mth.clamp((int) Math.round(x + (y - x) * k), 0, 255) << at;
        }
        return out;
    }
}
