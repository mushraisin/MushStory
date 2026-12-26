package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.mce.data.model.Enums;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A thing on a picture of its own: so it can be lit by a lamp and throw a shadow, whatever model it has (D157). */
final class ThingPicture {
    /** A shadow is this many pictures that lie a little beside each other. */
    private static final int SOFT = 26;

    private RenderTarget target;
    private float cx, cy, half;

    /** Paints the thing around a point of the window; {@code lamp} is where the light comes from, y goes down. */
    void paint(GuiGraphics g, ItemStack stack, Quaternionf turned, float cx, float cy, float size, Vector3f lamp) {
        this.cx = cx;
        this.cy = cy;
        half = size * 0.95f;
        g.flush();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (target == null) target = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (target.width != main.width || target.height != main.height)
            target.resize(main.width, main.height, Minecraft.ON_OSX);
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        PoseStack pose = new PoseStack();
        pose.translate(cx, cy, 0);
        item(g, pose, stack, turned, size, lamp);
        main.bindWrite(true);
    }

    private static void item(
            GuiGraphics g, PoseStack pose, ItemStack stack, Quaternionf turned, float size, Vector3f lamp) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, null, 0);
        pose.scale(size, -size, size);
        pose.mulPose(turned);
        // the face of a block looks north, that of a flat thing, a chest or a head south
        if (model.isGui3d() && !model.isCustomRenderer()) pose.mulPose(new Quaternionf().rotateY(Mth.PI));
        if (lamp == null) Lighting.setupForFlatItems();
        else RenderSystem.setShaderLights(new Vector3f(lamp).normalize(), new Vector3f(-0.15f, 0.1f, 0.5f));
        mc.getItemRenderer()
                .render(
                        stack,
                        ItemDisplayContext.NONE,
                        false,
                        pose,
                        g.bufferSource(),
                        LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY,
                        model);
        g.flush();
        Lighting.setupFor3DItems();
    }

    /** The thing itself in the colour of the light. */
    void draw(GuiGraphics g, float red, float green, float blue) {
        begin(g, red, green, blue, 1);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad(g, b, 0, 0, 1);
        end(b);
    }

    /**
     * @param dx how far from the thing its shadow falls
     * @param grow how much larger it is
     * @param soft how far its edge goes over into light
     */
    void shadow(GuiGraphics g, float dx, float dy, float grow, float soft, float dark) {
        if (dark <= 0.01f) return;
        begin(g, 0, 0, 0, 1 - (float) Math.pow(1 - Math.min(0.98f, dark), 1.0 / SOFT));
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int i = 0; i < SOFT; i++) {
            double a = i * 2.39996, r = soft * Math.sqrt((i + 0.5) / SOFT);
            quad(g, b, dx + (float) (Math.cos(a) * r), dy + (float) (Math.sin(a) * r), grow);
        }
        end(b);
    }

    private void begin(GuiGraphics g, float red, float green, float blue, float alpha) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        RenderSystem.setShaderColor(red, green, blue, alpha);
    }

    private static void end(BufferBuilder b) {
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
    }

    private void quad(GuiGraphics g, BufferBuilder b, float dx, float dy, float grow) {
        Matrix4f at = g.pose().last().pose();
        float w = g.guiWidth(), h = g.guiHeight();
        float u0 = (cx - half) / w, u1 = (cx + half) / w, v0 = 1 - (cy - half) / h, v1 = 1 - (cy + half) / h;
        float x0 = cx + dx - half * grow, x1 = cx + dx + half * grow;
        float y0 = cy + dy - half * grow, y1 = cy + dy + half * grow;
        b.addVertex(at, x0, y1, 0).setUv(u0, v1);
        b.addVertex(at, x1, y1, 0).setUv(u1, v1);
        b.addVertex(at, x1, y0, 0).setUv(u1, v0);
        b.addVertex(at, x0, y0, 0).setUv(u0, v0);
    }

    void close() {
        if (target != null) target.destroyBuffers();
        target = null;
    }

    // --- pictures to count with ---

    /** What is painted on nothing, as ARGB. Only while the window is drawn. */
    static int[] shot(int width, int height, Consumer<GuiGraphics> paint) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget into = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        into.setClearColor(0, 0, 0, 0);
        into.clear(Minecraft.ON_OSX);
        into.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(
                new Matrix4f().setOrtho(0, width, height, 0, 1000, ClientHooks.getGuiFarPlane()),
                VertexSorting.ORTHOGRAPHIC_Z);
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        paint.accept(g);
        g.flush();
        RenderSystem.restoreProjectionMatrix();
        int[] out = new int[width * height];
        into.bindRead();
        try (NativeImage image = new NativeImage(width, height, false)) {
            image.downloadTexture(0, false);
            for (int y = 0; y < height; y++)
                for (int x = 0; x < width; x++) {
                    int c = image.getPixelRGBA(x, height - 1 - y);
                    out[y * width + x] = c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255;
                }
        }
        into.unbindRead();
        into.destroyBuffers();
        mc.getMainRenderTarget().bindWrite(true);
        return out;
    }

    /** How a thing has to be turned so that this side looks at the player. */
    static Quaternionf facing(Enums.ItemSide side) {
        return switch (side) {
            case FRONT -> new Quaternionf();
            case BACK -> new Quaternionf().rotateY(Mth.PI);
            case LEFT -> new Quaternionf().rotateY(Mth.HALF_PI);
            case RIGHT -> new Quaternionf().rotateY(-Mth.HALF_PI);
            case TOP -> new Quaternionf().rotateX(Mth.HALF_PI);
            case BOTTOM -> new Quaternionf().rotateX(-Mth.HALF_PI);
        };
    }

    /** One side of a thing, without light and shadow. */
    static int[] side(ItemStack stack, Enums.ItemSide side, int size) {
        return shot(size, size, g -> {
            PoseStack pose = new PoseStack();
            pose.translate(size / 2f, size / 2f, 0);
            item(g, pose, stack, facing(side), size, null);
        });
    }
}
