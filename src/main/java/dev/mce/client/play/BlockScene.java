package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.light.StoryLights;
import dev.mce.client.look.SceneSet;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Lamp;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A place of blocks in the dark, high over the world, that a window is about (D166, D171). It comes out of the dark and
 * goes back into it; the picture turns a little after the mouse.
 */
abstract class BlockScene {
    private static final int ABOVE = 1400;
    static final Vector3f UP = new Vector3f(0, 1, 0);

    protected final PlayTools tools;
    private final NightSky sky = new NightSky();
    /** Null while nothing of it is seen. */
    protected IsleLook isle;
    /** The middle of its floor. */
    protected Vec3 middle;

    protected double clock;
    private boolean wanted;
    private float veil, mouseX, mouseY, seenX, seenY;
    private long last;

    BlockScene(PlayTools tools) {
        this.tools = tools;
    }

    static Lamp far(int color, double power) {
        return new Lamp(color, power, 40, Optional.empty(), 0.35, 0, false, 0);
    }

    // --- what each place has of its own ---

    /** From the middle: where the picture is seen from, and what stands in the middle of it. */
    protected abstract Vec3 eye();

    protected abstract Vec3 aim();

    protected abstract double wide();

    protected abstract BlockLand make();

    /** Under this name an author arranges it. */
    protected abstract String name();

    /** What an author can move besides the camera, and where it is now. */
    protected abstract Map<String, Vec3> handles();

    protected Vec3 moved(String what) {
        return SceneSet.moved(name(), what);
    }

    Vec3 from() {
        return eye().add(moved("eye"));
    }

    Vec3 to() {
        return aim().add(moved("aim"));
    }

    /** Everything that lives in it goes. */
    protected abstract void gone();

    /** @param dt seconds */
    protected abstract void step(float dt);

    /** In the space of the place. */
    protected abstract void things(PoseStack pose, MultiBufferSource to);

    /** Bodies and what else counts from the camera. */
    protected void bodies(PoseStack pose, MultiBufferSource to, Vec3 eye) {}

    /** What shines by itself; it hides nothing. */
    protected void shine(PoseStack pose, MultiBufferSource to) {}

    /** @param o from the camera to the middle */
    protected abstract void lamps(StoryLights lights, Vec3 o);

    // --- coming and going ---

    protected void come() {
        if (on()) shut();
        wanted = true;
    }

    protected boolean stays() {
        return wanted;
    }

    void leave() {
        wanted = false;
    }

    boolean on() {
        return isle != null;
    }

    boolean busy() {
        return wanted || on() || veil > 0;
    }

    float seen() {
        return on() ? 1 - veil : 0;
    }

    /** @param x, y the mouse from the middle of the screen, -1 to 1 */
    protected void mouse(float x, float y) {
        mouseX = x;
        mouseY = y;
    }

    void shut() {
        wanted = false;
        if (isle != null) {
            isle.close();
            gone();
            SceneHands.gone(this);
        }
        isle = null;
        veil = 0;
    }

    private void build() {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        middle = new Vec3(Mth.floor(p.getX()) + 0.5, mc.level.getMaxBuildHeight() + ABOVE, Mth.floor(p.getZ()) + 0.5);
        sky.clear();
        isle = new IsleLook(make().isle());
        SceneHands.here(this);
    }

    void step() {
        long now = net.minecraft.Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        boolean dark = wanted != on();
        veil = Mth.clamp(veil + (dark ? dt * 4 : -dt * 2.6f), 0, 1);
        if (veil >= 1 && dark) {
            if (wanted) build();
            else {
                shut();
                veil = 1;
            }
        }
        if (!on()) return;
        clock += dt;
        seenX += (mouseX - seenX) * Math.min(1, dt * 4);
        seenY += (mouseY - seenY) * Math.min(1, dt * 4);
        step(dt);
    }

    /** What its blocks do to light. @param o from the camera to the middle */
    protected StoryLights.Room room(Vec3 o) {
        return isle.room(new Matrix4f().translation(o.toVector3f()));
    }

    // --- the picture ---

    /** Places on the screen, from its left upper corner. */
    protected float[] spot(Vec3 fromMiddle) {
        var w = Minecraft.getInstance().getWindow();
        int width = w.getGuiScaledWidth(), height = w.getGuiScaledHeight();
        var at = tools.screen().of(width, height, middle.add(fromMiddle));
        return new float[] {at.x() + width / 2f, at.y() + height / 2f};
    }

    /** So many dots of the window a block has that is so far from where the picture is seen from. */
    protected double dots(double z) {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight()
                / (2 * Math.tan(Math.toRadians(wide() / 2)) * (from().z - z));
    }

    void camera(CameraPlacedEvent e) {
        if (!on()) return;
        double sway = Math.sin(clock * 0.4) * 0.03;
        Vec3 eye = middle.add(from()).add(seenX * 0.22 + sway, -seenY * 0.1, 0), to = middle.add(to()).subtract(eye);
        e.put(eye, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), (float)
                -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
    }

    void fov(ViewportEvent.ComputeFov e) {
        if (on()) e.setFOV(wide());
    }

    void fog(ViewportEvent.RenderFog e) {
        if (on()) NightSky.clear(e);
    }

    void veil(GuiGraphics g) {
        if (veil > 0.004) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF000000 | Tint.NIGHT_MENU_DARK.now(), veil));
    }

    void render(RenderLevelStageEvent e) {
        if (!on()) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            sky.sky(e.getCamera(), e.getModelViewMatrix());
            SceneSet.picture(name()).ifPresent(BlockScene::behind);
        }
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) all(e);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS && SceneSet.picture(name()).isEmpty())
            isle.draw(see(e), e.getProjectionMatrix(), true);
    }

    /** An own picture over the whole screen, behind all that lives in the place. */
    private static void behind(dev.mce.client.look.Pictures.Picture p) {
        var w = Minecraft.getInstance().getWindow();
        float screen = (float) w.getWidth() / w.getHeight(), own = (float) p.width() / p.height();
        float u = Math.min(1, screen / own) / 2, v = Math.min(1, own / screen) / 2; // the middle of it, never stretched
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, p.id());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(-1, -1, 0).setUv(0.5f - u, 0.5f + v);
        b.addVertex(1, -1, 0).setUv(0.5f + u, 0.5f + v);
        b.addVertex(1, 1, 0).setUv(0.5f + u, 0.5f - v);
        b.addVertex(-1, 1, 0).setUv(0.5f - u, 0.5f - v);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.restoreProjectionMatrix();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    protected Matrix4f see(RenderLevelStageEvent e) {
        Vec3 o = middle.subtract(e.getCamera().getPosition());
        return new Matrix4f(e.getModelViewMatrix()).translate((float) o.x, (float) o.y, (float) o.z);
    }

    private void all(RenderLevelStageEvent e) {
        Vec3 eye = e.getCamera().getPosition(), o = middle.subtract(eye);
        var to = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = e.getPoseStack();
        boolean blocks = SceneSet.picture(name()).isEmpty();
        if (blocks) isle.draw(see(e), e.getProjectionMatrix(), false);
        pose.pushPose();
        pose.translate(o.x, o.y, o.z);
        if (blocks) isle.bodies(pose, to);
        things(pose, to);
        pose.popPose();
        bodies(pose, to, eye);
        to.endBatch();
        pose.pushPose();
        pose.translate(o.x, o.y, o.z);
        shine(pose, to);
        pose.popPose();
        to.endBatch();
        tools.lights().night(9);
        lamps(tools.lights(), o);
    }
}
