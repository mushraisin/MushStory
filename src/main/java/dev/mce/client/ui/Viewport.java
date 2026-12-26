package dev.mce.client.ui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Shows the whole picture of the game in a part of the screen (D51), so panels lie beside it and not over
 * it. What is drawn after {@link #push} and mouse places through {@link #x} count as on the full screen.
 */
public final class Viewport implements AutoCloseable {
    private static final int BEHIND = 0xFF0E111A;

    private TextureTarget copy;
    private float x, y, scale = 1;
    private int width, height;
    /** The picture taken last stays while the game shows something else. */
    public boolean holds;

    /** The picture goes into the left upper part of the screen, up to {@code right} and {@code bottom}. */
    public void fit(int width, int height, int right, int bottom) {
        fit(width, height, 0, right, bottom);
    }

    /** The same, under {@code above}. */
    public void fit(int width, int height, int above, int right, int bottom) {
        fit(width, height, 0, above, right, bottom);
    }

    /** As large as it can be between these sides, in the middle of them. */
    public void fit(int width, int height, int left, int above, int right, int bottom) {
        this.width = width;
        this.height = height;
        scale = Math.max(0.2f, Math.min((right - left) / (float) width, (bottom - above) / (float) height));
        x = Projection.snap(left + (right - left - width * scale) / 2);
        y = Projection.snap(above + (bottom - above - height * scale) / 2);
    }

    /** Where a place of the full screen is in the window. */
    public float outX(double x) {
        return (float) (this.x + x * scale);
    }

    public float outY(double y) {
        return (float) (this.y + y * scale);
    }

    public float right() {
        return x + width * scale;
    }

    public float bottom() {
        return y + height * scale;
    }

    public void whole(int width, int height) {
        this.width = width;
        this.height = height;
        scale = 1;
        x = y = 0;
    }

    public float left() {
        return x;
    }

    public float top() {
        return y;
    }

    public double x(double mx) {
        return (mx - x) / scale;
    }

    public double y(double my) {
        return (my - y) / scale;
    }

    public boolean has(double mx, double my) {
        return x(mx) >= 0 && x(mx) < width && y(my) >= 0 && y(my) < height;
    }

    /** Before anything else of a window is drawn: takes what is on the screen and makes it smaller. */
    public void draw(GuiGraphics g) {
        if (scale == 1) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (copy.width != main.width || copy.height != main.height)
            copy.resize(main.width, main.height, Minecraft.ON_OSX);
        g.flush();
        int w = main.width, h = main.height;
        if (!holds) paste(main, copy, 0, 0, w, h);
        main.bindWrite(false);
        g.fill(0, 0, width, height, BEHIND);
        g.flush();
        float px = w / (float) width; // pixels in one unit; the picture counts from below
        int x0 = Math.round(x * px), y1 = h - Math.round(y * px);
        paste(copy, main, x0, y1 - Math.round(h * scale), x0 + Math.round(w * scale), y1);
        main.bindWrite(false);
    }

    private static void paste(RenderTarget from, RenderTarget to, int x0, int y0, int x1, int y1) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        GlStateManager._glBlitFrameBuffer(
                0, 0, from.width, from.height, x0, y0, x1, y1, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
    }

    /** From here to {@link #pop} places are those of the full screen. */
    public void push(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
    }

    public void pop(GuiGraphics g) {
        g.pose().popPose();
    }

    @Override
    public void close() {
        if (copy != null) copy.destroyBuffers();
        copy = null;
    }
}
