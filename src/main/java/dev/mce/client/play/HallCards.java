package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Photos of memories that float on the water before the player (D141). */
final class HallCards {
    /** In blocks: a whole card, its rim, the lower rim, how thick it is. */
    private static final float WIDE = 0.40f, HIGH = 0.305f, RIM = 0.022f, LOW = 0.075f, THICK = 0.012f;

    private static final float APART = 0.47f, NEAR = 0.72f, LEAN = 40 * Mth.DEG_TO_RAD;

    private static final class Card {
        GrowLook.Memory of;
        /** Where it is now and where it floats to; below 0 under the water. */
        double x, deep = -0.25, lifted;
    }

    private final GrowLook all;
    private final Map<GrowLook.Memory, Card> cards = new HashMap<>();
    private List<GrowLook.Memory> free = List.of();
    private double clock;
    int first;

    HallCards(GrowLook all) {
        this.all = all;
    }

    /** @param many so many can be seen at once; {@code middle} is where the row has its middle */
    void step(float dt, int many, double middle, GrowLook.Memory held, GrowLook.Memory over) {
        clock += dt;
        List<GrowLook.Memory> now = all.free();
        now.remove(held);
        first = Mth.clamp(first, 0, Math.max(0, now.size() - many));
        free = now.subList(first, Math.min(now.size(), first + many));
        cards.keySet().retainAll(all.memories);
        for (GrowLook.Memory m : all.memories) {
            int i = free.indexOf(m);
            Card c = cards.get(m);
            if (i < 0) {
                cards.remove(m);
                continue;
            }
            double x = middle + (i - (free.size() - 1) / 2.0) * APART;
            if (c == null) {
                cards.put(m, c = new Card());
                c.of = m;
                c.x = x;
            }
            double k = 1 - Math.exp(-dt * 5);
            c.x += (x - c.x) * k;
            c.deep += (0 - c.deep) * k * 0.7;
            c.lifted += ((m == over ? 1 : 0) - c.lifted) * (1 - Math.exp(-dt * 12));
        }
    }

    boolean more() {
        return all.free().size() > free.size();
    }

    int shown() {
        return free.size();
    }

    /** Left to right, up, and out of the card; then its middle, all in the place. */
    private Vector3f[] stands(Card c, double water) {
        int seed = Mth.murmurHash3Mixer(c.of.text.hashCode());
        double a = (seed & 255) / 255.0 - 0.5, b = (seed >> 8 & 255) / 255.0;
        float turn = (float) ((a * 0.34 + Math.sin(clock * 0.5 + b * 9) * 0.05) * (1 - c.lifted)),
                lean = (float) (LEAN + Math.sin(clock * 0.8 + b * 7) * 0.04 + c.lifted * 0.4);
        Vector3f right = new Vector3f(1, 0, 0).rotateZ((float) Math.sin(clock * 0.9 + b * 5) * 0.03f).rotateY(turn),
                up = new Vector3f(0, Mth.sin(lean), -Mth.cos(lean)).rotateY(turn);
        double y = water + 0.055 + Math.sin(clock * 1.1 + b * 6) * 0.008 + c.deep + c.lifted * 0.07;
        Vector3f middle = new Vector3f((float) c.x, (float) y, (float) (NEAR + (b - 0.5) * 0.12 + c.lifted * 0.05));
        return new Vector3f[] {right, up, new Vector3f(right).cross(up), middle};
    }

    private static Vector3f at(Vector3f[] s, float x, float y, float z) {
        return new Vector3f(s[3])
                .add(new Vector3f(s[0]).mul(x))
                .add(new Vector3f(s[1]).mul(y))
                .add(new Vector3f(s[2]).mul(z));
    }

    /** The corners of a card in the place, to find what is under the mouse. */
    List<Vector3f> corners(GrowLook.Memory m, double water) {
        Card c = cards.get(m);
        if (c == null) return List.of();
        Vector3f[] s = stands(c, water);
        List<Vector3f> out = new ArrayList<>();
        for (int[] k : new int[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}})
            out.add(at(s, k[0] * WIDE / 2, k[1] * HIGH / 2, 0));
        return out;
    }

    List<GrowLook.Memory> free() {
        return free;
    }

    /** @param see from the place to the camera */
    void draw(Matrix4f see, double water) {
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        for (GrowLook.Memory m : free) {
            Card c = cards.get(m);
            if (c == null) continue;
            Vector3f[] s = stands(c, water);
            float lit = (float) (0.62 + 0.38 * c.lifted);
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float w = WIDE / 2, h = HIGH / 2;
            int paper = GlassPaint.shade(0xE8DCC2, lit), edge = GlassPaint.shade(0x9C8E7C, lit), kind = all.color(m.kind);
            quad(b, see, s, -w, -h, w, h, 0, paper);
            quad(b, see, s, -w, -h, w, h, -THICK, edge);
            sides(b, see, s, w, h, edge);
            quad(b, see, s, -w + RIM - 0.006f, -h + LOW - 0.006f, w - RIM + 0.006f, h - RIM + 0.006f, 0.001f, 0x241C24);
            quad(b, see, s, -w + RIM, -h + LOW, w - RIM, h - RIM, 0.002f, GlassPaint.tone(kind, 0.3));
            // how much of it is left, in the colour of its kind
            float from = -w + RIM, to = w - RIM, y0 = -h + 0.028f, y1 = -h + 0.05f;
            quad(b, see, s, from, y0, to, y1, 0.001f, GlassPaint.shade(0x8D8072, lit));
            quad(b, see, s, from, y0, from + (to - from) * (float) m.left, y1, 0.002f, GlassPaint.shade(kind, 0.3 + lit * 0.7));
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(b.buildOrThrow());
            if (m.texture != null) picture(see, s, m, w, h, lit);
        }
        RenderSystem.enableCull();
    }

    /** An old photo loses its colours. */
    private static void picture(Matrix4f see, Vector3f[] s, GrowLook.Memory m, float w, float h, float lit) {
        float old = (float) (0.45 + 0.55 * m.fresh());
        int c = 0xFF000000
                | (int) (255 * lit) << 16
                | (int) (255 * lit * (0.75f + 0.25f * old)) << 8
                | (int) (255 * lit * old);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, m.texture);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferBuilder b =
                Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float x0 = -w + RIM, x1 = w - RIM, y0 = -h + LOW, y1 = h - RIM, z = 0.003f;
        put(b, see, at(s, x0, y1, z)).setUv(0, 0).setColor(c);
        put(b, see, at(s, x0, y0, z)).setUv(0, 1).setColor(c);
        put(b, see, at(s, x1, y0, z)).setUv(1, 1).setColor(c);
        put(b, see, at(s, x1, y1, z)).setUv(1, 0).setColor(c);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static VertexConsumer put(BufferBuilder b, Matrix4f see, Vector3f at) {
        return b.addVertex(see, at.x, at.y, at.z);
    }

    private static void quad(
            BufferBuilder b, Matrix4f see, Vector3f[] s, float x0, float y0, float x1, float y1, float z, int rgb) {
        put(b, see, at(s, x0, y1, z)).setColor(0xFF000000 | rgb);
        put(b, see, at(s, x0, y0, z)).setColor(0xFF000000 | rgb);
        put(b, see, at(s, x1, y0, z)).setColor(0xFF000000 | rgb);
        put(b, see, at(s, x1, y1, z)).setColor(0xFF000000 | rgb);
    }

    private static void sides(BufferBuilder b, Matrix4f see, Vector3f[] s, float w, float h, int rgb) {
        float[][] round = {{-w, -h}, {w, -h}, {w, h}, {-w, h}};
        for (int i = 0; i < 4; i++) {
            float[] p = round[i], q = round[(i + 1) % 4];
            put(b, see, at(s, p[0], p[1], 0)).setColor(0xFF000000 | rgb);
            put(b, see, at(s, p[0], p[1], -THICK)).setColor(0xFF000000 | rgb);
            put(b, see, at(s, q[0], q[1], -THICK)).setColor(0xFF000000 | rgb);
            put(b, see, at(s, q[0], q[1], 0)).setColor(0xFF000000 | rgb);
        }
    }
}
