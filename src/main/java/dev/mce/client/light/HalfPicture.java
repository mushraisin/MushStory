package dev.mce.client.light;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Half as wide and high as the screen, with numbers fine and big enough for light (D76). */
final class HalfPicture extends TextureTarget {
    HalfPicture(int width, int height) {
        super(half(width), half(height), false, Minecraft.ON_OSX);
        setClearColor(0, 0, 0, 0);
    }

    static int half(int size) {
        return Math.max(1, (size + 1) / 2);
    }

    void fit(int w, int h) {
        if (width != half(w) || height != half(h)) resize(half(w), half(h), Minecraft.ON_OSX);
    }

    @Override
    public void createBuffers(int w, int h, boolean clearError) {
        super.createBuffers(w, h, clearError);
        GlStateManager._bindTexture(colorTextureId);
        GlStateManager._texImage2D(
                GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, width, height, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
        GlStateManager._bindTexture(0);
    }
}
