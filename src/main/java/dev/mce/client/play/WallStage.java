package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.mce.client.look.Tint;
import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * A wall of blocks in the dark and the moth that lights it (D107): names of chapters, memories and the end of a story are
 * shown on it. Places are counted in blocks of the wall from its lower left corner, z comes to the one who looks.
 */
final class WallStage {
    /** One block of the wall beside the moth, which is as big as in the world. */
    static final float BLOCK = 1 / 16f;

    private static final float VIEW = (float) Math.toRadians(40), NEAR = 0.05f, FAR = 60;
    private static final ResourceLocation SHADER = ResourceLocation.fromNamespaceAndPath("mce", "wall");

    /** A light that stands still. */
    record Lamp(Vec3 at, float power) {}

    final Relief wall;
    final Moth moth;
    final NightSky dust = new NightSky();
    /** What the letters throw on the wall. */
    int tone = 0xFFE0A8;

    float letters = 1, air = 1;
    /** The world is seen behind: each letter comes when the moth is there, and goes block by block. */
    boolean bare;

    List<Lamp> lamps = List.of();
    /** Hangs on the wall. */
    static final class Picture {
        final int x, y, w, h;
        ResourceLocation texture;
        /** 0 is dark, 1 as it was. */
        float shown;

        Picture(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    List<Picture> pictures = List.of();
    /** What else stands in the picture. */
    Things things = (eye, pose, to) -> {};

    /** Draws with places in blocks as the moth has them, see {@link #real}. */
    interface Things {
        void draw(Vec3 eye, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource to);
    }

    private static final int PIECE = 48;

    /** Made when they are seen, thrown away when they are far. */
    private final Map<Integer, VertexBuffer> pieces = new HashMap<>();

    private final TextureAtlasSprite[] sprites;
    private boolean here = true;
    private final DynamicTexture numbers;
    private Matrix4f lens = new Matrix4f(), view = new Matrix4f();
    private Vec3 eye = Vec3.ZERO;
    private int width, height;

    WallStage(PlayTools tools, Relief wall, String block, String letters, String frame, Vec3 moth) {
        this.wall = wall;
        this.moth = new Moth(tools, dust, real(moth));
        sprites = WallMesh.sprites(block, letters, frame);
        numbers = WallMesh.numbers(wall, 14);
        tone = tone(sprites[Relief.LETTER]);
    }

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), SHADER, DefaultVertexFormat.BLOCK), s -> {});
        } catch (IOException x) {
            // the wall is not drawn then
        }
    }

    /** The mean colour of a block, made bright. */
    static int tone(TextureAtlasSprite s) {
        long r = 0, g = 0, b = 0, n = 0;
        var c = s.contents();
        for (int y = 0; y < c.height(); y++)
            for (int x = 0; x < c.width(); x++) {
                int p = s.getPixelRGBA(0, x, y);
                r += p & 255;
                g += p >> 8 & 255;
                b += p >> 16 & 255;
                n++;
            }
        float most = Math.max(1, Math.max(r, Math.max(g, b)) / (float) n);
        return (int) (r / n / most * 255) << 16 | (int) (g / n / most * 255) << 8 | (int) (b / n / most * 255);
    }

    /** From blocks of the wall to those of the world. */
    static Vec3 real(Vec3 at) {
        return at.scale(BLOCK);
    }

    void gone() {
        if (!here) return;
        here = false;
        pieces.values().forEach(VertexBuffer::close);
        pieces.clear();
        numbers.close();
        moth.gone();
    }

    // --- the eye ---

    /** How far one has to stand to see so many blocks from side to side. */
    static double away(double wide, int width, int height) {
        return wide / 2 / Math.tan(VIEW / 2) * height / width;
    }

    void aim(Vec3 from, Vec3 to, int width, int height) {
        this.width = width;
        this.height = height;
        eye = real(from);
        Vec3 at = real(to);
        lens = new Matrix4f().perspective(VIEW, width / (float) height, NEAR, FAR);
        view = new Matrix4f().lookAt(eye.toVector3f(), at.toVector3f(), new Vector3f(0, 1, 0));
    }

    /** Where a point is in the window: x, y and how far it is. */
    Vec3 seen(Vec3 at) {
        Vec3 r = real(at);
        Vector4f v = lens.transform(view.transform(new Vector4f((float) r.x, (float) r.y, (float) r.z, 1)));
        return new Vec3((v.x / v.w + 1) / 2 * width, (1 - v.y / v.w) / 2 * height, v.w);
    }

    // --- the picture ---

    /** @param time in ticks, letters begin to shine by it */
    void draw(GuiGraphics g, float time) {
        ShaderInstance shader = Minecraft.getInstance().gameRenderer.getShader(SHADER.toString());
        if (shader == null || !here) return;
        if (!bare) g.fill(0, 0, width, height, Tint.REEL_DARK.now()); // nothing of the world is seen beside the wall
        g.flush();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(lens, VertexSorting.DISTANCE_TO_ORIGIN);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        wall(shader, time);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack pose = new PoseStack();
        pose.mulPose(new Matrix4f(view).translate((float) eye.x, (float) eye.y, (float) eye.z));
        var to = Minecraft.getInstance().renderBuffers().bufferSource();
        things.draw(eye, pose, to);
        to.endBatch();
        // glass shines by itself: no side that is seen is grey
        RenderSystem.setShaderLights(new Vector3f(0, 0.2f, 1).normalize(), new Vector3f(0, 1, 0.3f).normalize());
        moth.draw(eye, pose, to);
        to.endBatch();
        stack.set(new Matrix4f(view).translate((float) eye.x, (float) eye.y, (float) eye.z));
        RenderSystem.applyModelViewMatrix();
        dust.motes(eye, view.positiveX(new Vector3f()), view.positiveY(new Vector3f()));
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.enableBlend();
        com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
    }

    private void wall(ShaderInstance s, float time) {
        s.safeGetUniform("Size").set(wall.wide, (float) wall.tall);
        s.safeGetUniform("Top").set(wall.top() + 0.01f);
        s.safeGetUniform("Time").set(time);
        s.safeGetUniform("Bare").set(bare ? 1f : 0f);
        s.safeGetUniform("Air").set(0.075f * air, 0.095f * air, 0.15f * air);
        Vec3 m = moth.at().scale(1 / BLOCK);
        s.safeGetUniform("Moth").set((float) m.x, (float) m.y, (float) m.z, 2.3f * moth.power);
        s.safeGetUniform("Shines")
                .set((tone >> 16 & 255) / 255f, (tone >> 8 & 255) / 255f, (tone & 255) / 255f, letters);
        double x = eye.x / BLOCK;
        List<Lamp> near = lamps.stream()
                .filter(l -> l.power > 0)
                .sorted(Comparator.comparingDouble(l -> Math.abs(l.at.x - x)))
                .limit(4)
                .toList();
        for (int i = 0; i < 4; i++) {
            Lamp l = i < near.size() ? near.get(i) : new Lamp(Vec3.ZERO, 0);
            s.safeGetUniform("Lamp" + i).set((float) l.at.x, (float) l.at.y, (float) l.at.z, l.power);
        }
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        RenderSystem.setShaderTexture(1, numbers.getId());
        s.safeGetUniform("Shown").set(-1f);
        Matrix4f see = new Matrix4f(view).scale(BLOCK);
        double far = away() * width / height;
        pieces.entrySet().removeIf(p -> {
            boolean gone = Math.abs((p.getKey() + 0.5) * PIECE - x) > far + PIECE * 2;
            if (gone) p.getValue().close();
            return gone;
        });
        for (int i = 0; i * PIECE < wall.wide; i++) {
            if (Math.abs((i + 0.5) * PIECE - x) > far + PIECE) continue;
            VertexBuffer b = pieces.computeIfAbsent(i, k -> WallMesh.of(wall, sprites, k * PIECE, (k + 1) * PIECE));
            if (b == null) continue;
            b.bind();
            b.drawWithShader(see, lens, s);
        }
        VertexBuffer.unbind();
        for (Picture p : pictures) if (Math.abs(p.x + p.w / 2.0 - x) < far + p.w) picture(p, s, see);
    }

    /** How many blocks one sees up and down. */
    private double away() {
        return eye.z / BLOCK * Math.tan(VIEW / 2) * 2;
    }

    private void picture(Picture p, ShaderInstance s, Matrix4f see) {
        if (p.texture == null) return;
        s.safeGetUniform("Shown").set(p.shown);
        RenderSystem.setShaderTexture(0, p.texture);
        RenderSystem.setShader(() -> s);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        float z = 0.45f;
        float[][] at = {{0, 1}, {0, 0}, {1, 0}, {1, 1}};
        for (float[] c : at)
            b.addVertex(p.x + c[0] * p.w, p.y + c[1] * p.h, z)
                    .setColor(255, 255, 255, 255)
                    .setUv(c[0], 1 - c[1])
                    .setUv2(0, 0)
                    .setNormal(0, 0, 1);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(see);
        RenderSystem.applyModelViewMatrix();
        BufferUploader.drawWithShader(b.buildOrThrow());
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }
}
