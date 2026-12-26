package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.light.StoryLights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The large glass moth whose wings hold the memories (D141). Its places are counted from where the wings begin. */
final class HallMoth implements AutoCloseable {
    /** A dot of it in blocks. */
    static final float DOT = 1.64f / WingArt.TALL;

    /** Its body is a picture: how large, where the wings begin on it, and how wide it should be in blocks. */
    private static final ResourceLocation BODY =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/grow/moth.png");

    private static final int WIDE = 104, HIGH = 92, ROOT_X = 58, ROOT_Y = 40;
    private static final double LONG = 0.76;

    private final GrowLook all;
    private final WingArt art;
    private final WingMesh wing;
    private double clock, flutter;
    private boolean dirty = true;

    HallMoth(GrowLook all) {
        this.all = all;
        art = new WingArt(all.holds());
        wing = new WingMesh(art);
    }

    Glass glass() {
        return art.glass;
    }

    int w() {
        return art.w;
    }

    // --- what is in the panes ---

    void fill(boolean once) {
        for (int s = 0; s < all.skills(); s++)
            for (int i = 0; i < all.holds(s); i++) {
                GrowLook.Memory m = all.in(s, i);
                WingArt.Pane was = art.panes[s * 3 + i];
                dirty = true;
                if (m == null) {
                    art.panes[s * 3 + i] = null;
                    continue;
                }
                if (was == null || was.of != m) {
                    was = art.panes[s * 3 + i] = new WingArt.Pane();
                    was.of = m;
                    was.color = all.color(m.kind);
                    was.filled = once ? 1 : 0;
                    if (!once) flutter = 1;
                }
                was.fresh = (float) m.fresh();
            }
    }

    /** A picture may come later than its pane. */
    private void pictures() {
        for (WingArt.Pane p : art.panes) {
            if (p == null || p.picture != null || !(p.of instanceof GrowLook.Memory m) || m.picture == null) continue;
            NativeImage from = m.picture;
            p.wide = Math.min(96, from.getWidth());
            p.high = Math.max(1, from.getHeight() * p.wide / from.getWidth());
            int[] dots = new int[p.wide * p.high];
            for (int y = 0; y < p.high; y++)
                for (int x = 0; x < p.wide; x++)
                    dots[y * p.wide + x] = GlassPaint.rgb(
                            from.getPixelRGBA(x * from.getWidth() / p.wide, y * from.getHeight() / p.high));
            p.picture = dots;
            dirty = true;
        }
    }

    void step(float dt, int skill) {
        clock += dt;
        flutter = Math.max(0, flutter - dt * 1.1);
        pictures();
        for (int s = 0; s < art.near.length; s++) {
            float to = s == skill ? 1 : 0, was = art.near[s];
            if (was == to) continue;
            art.near[s] = Math.abs(to - was) < 0.03f ? to : was + (to - was) * (1 - (float) Math.exp(-dt * 10));
            dirty = true;
        }
        for (WingArt.Pane p : art.panes) if (p != null) p.filled = Math.min(1, p.filled + dt * 1.1f);
        if (dirty) dirty = wing.paint();
    }

    /** How much light comes through: the more memories, the more. */
    float full() {
        float n = 0;
        for (WingArt.Pane p : art.panes) if (p != null) n += p.filled;
        return n;
    }

    // --- where it is ---

    /** @param far the wing on its other side; {@code still}: as it is when it does not move */
    Matrix4f wing(boolean far, boolean still) {
        double breath = still ? 0 : Math.sin(clock * 0.9) * 2.2 + Math.sin(clock * 0.37 + 1) * 1.2;
        double beat = still ? 0 : Math.sin(flutter * flutter * 26) * 15 * flutter;
        Matrix4f m = new Matrix4f();
        if (far) m.rotateY((float) Math.toRadians(40 + breath * 1.2 + beat)).rotateZ((float) Math.toRadians(17));
        else m.rotateY((float) Math.toRadians(-13 - breath - beat));
        return m.scale(DOT);
    }

    /**
     * The dot of the near wing that is seen on this look.
     *
     * @param from, way from where it begins
     */
    double[] dot(Vector3f from, Vector3f way, boolean still) {
        Matrix4f back = wing(false, still).invert();
        Vector3f a = back.transformPosition(new Vector3f(from)), b = back.transformDirection(new Vector3f(way));
        double x = 0, y = 0, bent = 0;
        for (int i = 0; i < 4; i++) { // the wing is a little bent
            double t = (bent - a.z) / b.z;
            x = a.x + b.x * t;
            y = a.y + b.y * t;
            bent = WingMesh.bend((float) x, art.w);
        }
        return new double[] {x + art.glass.ox, art.glass.oy - y};
    }

    /** Where a dot of the near wing is. */
    Vector3f place(double x, double y, boolean still) {
        float dx = (float) x - art.glass.ox;
        return wing(false, still)
                .transformPosition(new Vector3f(dx, (float) (art.glass.oy - y), WingMesh.bend(dx, art.w)));
    }

    /** What a lamp before the near wing throws through it. */
    StoryLights.Stain stain(Vector3f root) {
        Matrix4f pane = new Matrix4f()
                .translation(art.glass.ox / (float) art.w, art.glass.oy / (float) art.h, 0)
                .scale(1f / art.w, -1f / art.h, 1)
                .mul(new Matrix4f().translation(root).mul(wing(false, false)).invert());
        return new StoryLights.Stain(wing.stain(), pane);
    }

    // --- drawing ---

    /** @param see from the camera to the screen; {@code root} is where the wings begin, from the camera */
    void draw(Matrix4f see, Matrix4f projection, Vector3f root) {
        var shader = Minecraft.getInstance().gameRenderer.getShader("mce:pane");
        if (shader == null) return;
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.setShader(() -> shader);
        shader.safeGetUniform("Time").set((float) (clock % 1000));
        shader.safeGetUniform("Shine").set(1 + 0.12f * (float) Math.sin(clock * 1.4));
        for (int i = 0; i < 2; i++) {
            Matrix4f own = wing(i == 0, false);
            Vector3f eye = new Matrix4f()
                    .translation(root)
                    .mul(own)
                    .invert()
                    .transformPosition(new Vector3f());
            shader.safeGetUniform("Eye").set(eye.x, eye.y, eye.z);
            shader.safeGetUniform("Heart").set(4f, 0f, 9f, 0.9f + 0.1f * Mth.sin((float) clock * 1.4f));
            shader.safeGetUniform("Dim").set(i == 0 ? 0.6f : 1f);
            Matrix4f to = new Matrix4f(see).translate(root).mul(own);
            wing.draw(to, projection, shader);
        }
        RenderSystem.disableBlend();
    }

    /**
     * The body, right on the dots of the screen.
     *
     * @param x, y where the wings begin in the window
     * @param block how large a block is there
     */
    void body(GuiGraphics g, double x, double y, double block, float alpha) {
        double real = Minecraft.getInstance().getWindow().getGuiScale();
        int dot = Math.max(1, (int) Math.round(LONG * block * real / WIDE));
        g.pose().pushPose();
        g.pose().scale((float) (1 / real), (float) (1 / real), 1);
        g.pose().translate(Math.round(x * real) - ROOT_X * dot, Math.round(y * real) - ROOT_Y * dot, 0);
        g.pose().scale(dot, dot, 1);
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        g.blit(BODY, 0, 0, 0, 0, WIDE, HIGH, WIDE, HIGH);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    @Override
    public void close() {
        wing.close();
    }
}
