package dev.mce.editor;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.anim.FaceLayer;
import dev.mce.client.anim.Mannequin;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.FaceDef.Marks;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Reach;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The figure of the animation editor (D23) seen from any side, without perspective (D45). */
final class FigureView implements Sight {
    private static final float BODY = 0.95f, EYES = 1.63f;

    private LivingEntity figure;
    private float size = 1; // of the figure, a person is 1
    private float turn = 200, tilt = 8; // from the front, a little from the side and above
    private float zoom = 1, height = BODY, panX, panY;
    private boolean near; // came nearer by itself, to show the face
    private int x0, y0, x1, y1;
    /** Where its skin has the parts of the face. */
    Marks places = Marks.NONE;
    /** What stands beside it, in the same depth. */
    java.util.function.Consumer<GuiGraphics> beside = g -> {};

    void init(Minecraft mc) {
        init(new Mannequin(mc.player));
    }

    void init(LivingEntity who) {
        figure = who;
        figure.setYRot(0); // a new body looks anywhere
        figure.setXRot(0);
        figure.yRotO = figure.xRotO = 0;
        figure.yHeadRot = figure.yHeadRotO = figure.yBodyRot = figure.yBodyRotO = 0;
    }

    /** Steps back from big ones and comes near to small ones, so all of them fit. */
    void fit(float wide, float tall) {
        float now = Math.clamp(Math.max(tall / 1.9f, wide / 0.8f), 0.2f, 12);
        if (now == size) return;
        size = now;
        home();
        height = tall / 2;
    }

    /** So that everything between two heights is seen. */
    void fit(float wide, float low, float high) {
        size = Math.clamp(Math.max((high - low) / 1.9f, wide / 2.4f), 0.4f, 12);
        home();
        height = (low + high) / 2;
    }

    /** On the screen, from forward, up, right. */
    float[] place(V3 at) {
        Vector3f p = look().transform(new Vector3f((float) -at.z(), (float) at.y(), (float) at.x()));
        return new float[] {cx() + p.x * scale(), cy() + (p.y + height) * scale()};
    }

    /** A way from forward, up, right to how it is seen: right, up, to the viewer. */
    Vector3f seen(Vector3f way) {
        Vector3f p = look().transform(new Vector3f(-way.z, way.y, way.x));
        return new Vector3f(p.x, -p.y, -p.z);
    }

    /** The other way round. */
    Vector3f back(Vector3f seen) {
        Vector3f p = look().conjugate().transform(new Vector3f(seen.x, -seen.y, -seen.z));
        return new Vector3f(p.z, p.y, -p.x);
    }

    void layout(int x0, int y0, int x1, int y1) {
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
    }

    boolean over(double mx, double my) {
        return mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    // --- the view ---

    void turn(double dx, double dy) {
        turn += (float) dx * 1.2f;
        tilt = Math.max(-90, Math.min(90, tilt + (float) dy));
    }

    void pan(double dx, double dy) {
        panX += (float) dx;
        panY += (float) dy;
    }

    /** Nearer or farther, to the place under the mouse. */
    void zoom(double mx, double my, double notches) {
        float before = zoom;
        zoom = (float) Math.clamp(zoom * Math.pow(1.15, notches), 0.5, 8);
        float by = zoom / before - 1;
        panX -= (float) (mx - cx()) * by;
        panY -= (float) (my - cy()) * by;
        near = false;
    }

    /** From the front, the side, or above; the same again looks from the other side. */
    void side(float turn, float tilt) {
        boolean again = this.turn == turn && this.tilt == tilt;
        this.turn = again ? turn + 180 : turn;
        this.tilt = tilt;
    }

    void view(float turn, float tilt, float zoom) {
        this.zoom = zoom;
        this.turn = turn;
        this.tilt = tilt;
    }

    void home() {
        zoom = 1;
        height = BODY * size;
        panX = panY = 0;
        near = false;
    }

    /** Comes nearer to see what the eyes and the mouth do, and goes back after. */
    void face(boolean on) {
        if (on && zoom < 2) {
            zoom = 3;
            height = EYES;
            turn = 190;
            tilt = 0;
            panX = panY = 0;
            near = true;
        } else if (!on && near) {
            home();
        }
    }

    // --- where things are ---

    private float cx() {
        return (x0 + x1) / 2f + panX;
    }

    private float cy() {
        return (y0 + y1) / 2f + panY;
    }

    float scale() {
        return (y1 - y0) / 2.75f * zoom / size;
    }

    private Quaternionf look() {
        return new Quaternionf()
                .rotateZ((float) Math.PI)
                .rotateX((float) Math.toRadians(-tilt))
                .rotateY((float) Math.toRadians(turn));
    }

    @Override
    public float[] spot(Vector3f model) {
        V3 b = Reach.toBody(model);
        Vector3f p = look().transform(new Vector3f((float) -b.z(), (float) b.y(), (float) b.x()));
        return new float[] {cx() + p.x * scale(), cy() + (p.y + height) * scale()};
    }

    @Override
    public Vector3f from(double mx, double my) {
        return model(new Vector3f((float) (mx - cx()) / scale(), (float) (my - cy()) / scale() - height, -20));
    }

    @Override
    public Vector3f way(double mx, double my) {
        return model(new Vector3f(0, 0, 1)).sub(model(new Vector3f())).normalize();
    }

    /** From the picture to the model. */
    private Vector3f model(Vector3f seen) {
        Vector3f p = look().conjugate().transform(seen);
        return Reach.toModel(p.z, p.y, -p.x);
    }

    /** From the picture to blocks from the feet: to the left, up, forward. */
    void into(com.mojang.blaze3d.vertex.PoseStack to) {
        to.translate(cx(), cy(), 50); // as the game draws a body in a window
        to.scale(scale(), scale(), -scale());
        to.translate(0, height, 0);
        to.mulPose(look());
    }

    // --- drawing ---

    void render(GuiGraphics g, BodyPose pose) {
        stage(g, () -> {}, true, pose);
    }

    /** Draws something in the frame of the picture. */
    void inside(GuiGraphics g, Runnable what) {
        g.enableScissor(x0 + 1, y0 + 1, x1 - 1, y1 - 1);
        what.run();
        g.disableScissor();
    }

    /** {@code behind} is drawn before the figure, which may be left out. */
    void stage(GuiGraphics g, Runnable behind, boolean somebody, BodyPose pose) {
        g.drawManaged(() -> Ui.inset(g, x0, y0, x1, y1));
        inside(g, () -> {
            g.drawManaged(() -> floor(g));
            behind.run();
            deep(g);
            if (somebody) body(g, pose);
            beside.accept(g);
            deep(g);
        });
    }

    /** Forgets how deep all before was: seen from below, the head is further than the ground of the window and was hidden. */
    private static void deep(GuiGraphics g) {
        g.flush();
        RenderSystem.clear(256, net.minecraft.client.Minecraft.ON_OSX); // only inside of the picture, as it is cut there
    }

    private void body(GuiGraphics g, BodyPose pose) {
        if (figure instanceof Mannequin m) m.pose(pose);
        places = FaceLayer.places(figure);
        InventoryScreen.renderEntityInInventory(
                g, cx(), cy(), scale(), new Vector3f(0, height, 0), look(), null, figure);
    }

    /** A net of blocks to stand on, so it is clear what is down and what is forward. */
    private void floor(GuiGraphics g) {
        for (int i = -2; i <= 2; i++) {
            line(g, i, -2, i, 2, i == 0 ? 0x50F2606A : 0x20FFFFFF);
            line(g, -2, i, 2, i, i == 0 ? 0x505C9DF5 : 0x20FFFFFF);
        }
    }

    private void line(GuiGraphics g, float f0, float r0, float f1, float r1, int color) {
        float[] a = spot(Reach.toModel(f0, 0, r0)), b = spot(Reach.toModel(f1, 0, r1));
        dev.mce.client.ui.Strokes.line(g, a[0], a[1], b[0], b[1], 1, color);
    }
}
