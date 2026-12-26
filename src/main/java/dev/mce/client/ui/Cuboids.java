package dev.mce.client.ui;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.sky.SkyStage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * Boxes with the textures of the blocks of the game (D87), for windows and for things in the world. All is counted in
 * pixels of a block, sixteen to a block, so everything in a picture has pixels of one size.
 */
public final class Cuboids {
    /** How light each side is, as the game has it: up, down, front and back, left and right. */
    private static final float UP = 1, DOWN = 0.5f, FRONT = 0.86f, SIDE = 0.64f;

    private final VertexConsumer to;
    private final PoseStack pose;
    private int light = LightTexture.FULL_BRIGHT, tint = 0xFFFFFFFF;

    public Cuboids(VertexConsumer to, PoseStack pose) {
        this.to = to;
        this.pose = pose;
    }

    /** For a window; {@code g.flush()} after it. */
    public static Cuboids of(GuiGraphics g) {
        return new Cuboids(g.bufferSource().getBuffer(RenderType.text(InventoryMenu.BLOCK_ATLAS)), g.pose());
    }

    public static RenderType world() {
        return RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
    }

    /** For light: it adds to what is behind it and hides nothing. */
    public static RenderType shine() {
        return SkyStage.throughPack() ? Shine.IN_PACK : Shine.TYPE;
    }

    private static final class Shine extends RenderStateShard {
        private static final RenderType TYPE = type("mce_shine", RENDERTYPE_LIGHTNING_SHADER);
        /** Packs paint lightning in a colour of their own, whatever is asked for. */
        private static final RenderType IN_PACK = type("mce_shine_in_pack", POSITION_COLOR_SHADER);

        private static RenderType type(String name, ShaderStateShard shader) {
            return RenderType.create(
                    name,
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    1536,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(shader)
                            .setWriteMaskState(COLOR_WRITE)
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .createCompositeState(false));
        }

        private Shine() {
            super("", () -> {}, () -> {});
        }
    }

    public Cuboids light(int light) {
        this.light = light;
        return this;
    }

    /** What the next boxes are multiplied with. */
    public Cuboids tint(int argb) {
        tint = argb;
        return this;
    }

    public Cuboids box(String texture, float x, float y, float z, float w, float h, float d) {
        return box(texture, texture, x, y, z, w, h, d);
    }

    /** A box from its left lower back corner; the front may have a texture of its own. */
    public Cuboids box(String texture, String front, float x, float y, float z, float w, float h, float d) {
        TextureAtlasSprite s = sprite(texture), f = sprite(front);
        side(f, FRONT, 0, 0, 1, w, h, (a, b) -> new float[] {x + a, y + h - b, z + d});
        side(s, FRONT, 0, 0, -1, w, h, (a, b) -> new float[] {x + w - a, y + h - b, z});
        side(s, UP, 0, 1, 0, w, d, (a, b) -> new float[] {x + a, y + h, z + b});
        side(s, DOWN, 0, -1, 0, w, d, (a, b) -> new float[] {x + a, y, z + d - b});
        side(s, SIDE, 1, 0, 0, d, h, (a, b) -> new float[] {x + w, y + h - b, z + d - a});
        side(s, SIDE, -1, 0, 0, d, h, (a, b) -> new float[] {x, y + h - b, z + a});
        return this;
    }

    /** A flat piece that looks to the front. */
    public Cuboids flat(String texture, float x, float y, float z, float w, float h) {
        side(sprite(texture), 1, 0, 0, 1, w, h, (a, b) -> new float[] {x + a, y + h - b, z});
        return this;
    }

    private interface Place {
        float[] at(float a, float b);
    }

    /** A side larger than a block is made of several pictures. */
    private void side(TextureAtlasSprite s, float shade, int nx, int ny, int nz, float w, float h, Place p) {
        for (float a = 0; a < w - 0.01f; a += 16)
            for (float b = 0; b < h - 0.01f; b += 16) {
                float a1 = Math.min(w, a + 16), b1 = Math.min(h, b + 16);
                float u = (a1 - a) / 16, v = (b1 - b) / 16;
                dot(p.at(a, b), s.getU(0), s.getV(0), shade, nx, ny, nz);
                dot(p.at(a, b1), s.getU(0), s.getV(v), shade, nx, ny, nz);
                dot(p.at(a1, b1), s.getU(u), s.getV(v), shade, nx, ny, nz);
                dot(p.at(a1, b), s.getU(u), s.getV(0), shade, nx, ny, nz);
            }
    }

    private void dot(float[] at, float u, float v, float shade, int nx, int ny, int nz) {
        int r = (int) ((tint >> 16 & 255) * shade),
                g = (int) ((tint >> 8 & 255) * shade),
                b = (int) ((tint & 255) * shade);
        to.addVertex(pose.last(), at[0], at[1], at[2])
                .setColor(r, g, b, tint >>> 24)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose.last(), nx, ny, nz);
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.withDefaultNamespace("block/" + name));
    }
}
