package dev.mce.editor;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Small pictures of the shots of a scene (D184): taken from the game itself, one near the beginning and one near the end. */
final class CutThumbs implements AutoCloseable {
    static final int WIDE = 160, TALL = 90;
    private static final int ACROSS = 6, DOWN = 11;
    /** Frames the game needs before what is asked for is really on the screen. */
    private static final int WAIT = 2;

    private record Take(JsonObject first, boolean end, int time, int sum) {}

    private static final class Shown {
        final int[] cell = {-1, -1};
        final int[] sum = new int[2];
        int number;
    }

    private final Map<JsonObject, Shown> all = new IdentityHashMap<>();
    private TextureTarget sheet;
    private List<Shots.Shot> shots = List.of();
    private Take wants;
    private int since;

    private static int sum(Shots.Shot s) {
        return s.keys().hashCode() * 31 + s.till() - s.from();
    }

    private static int moment(Shots.Shot s, boolean end) {
        int long_ = s.till() - s.from();
        return end ? Math.max(s.from(), s.till() - 2) : s.from() + Math.min(10, long_ / 4);
    }

    /** After undo or a copy a shot is another object with the same in it: it takes over the picture it had. */
    void follow(List<Shots.Shot> now) {
        shots = now;
        List<Shots.Shot> fresh = new ArrayList<>();
        Map<JsonObject, Shown> had = new IdentityHashMap<>(all);
        for (Shots.Shot s : now) {
            Shown have = had.remove(s.first());
            if (have == null) fresh.add(s);
            else have.number = s.number();
        }
        for (Shots.Shot s : fresh) {
            int sum = sum(s);
            JsonObject from = null;
            for (var e : had.entrySet())
                if (e.getValue().sum[0] == sum || from == null && e.getValue().number == s.number()) from = e.getKey();
            if (from == null) continue;
            all.remove(from);
            all.put(s.first(), had.remove(from));
        }
    }

    /** A place on the sheet that no shot of now uses. */
    private int room() {
        boolean[] used = new boolean[ACROSS * DOWN];
        for (Shots.Shot s : shots) {
            Shown have = all.get(s.first());
            if (have == null) continue;
            for (int c : have.cell) if (c >= 0) used[c] = true;
        }
        for (int i = 0; i < used.length; i++) if (!used[i]) return i;
        return 0;
    }

    /** The moment of the next picture to take, or -1 when all are there. Ask once a frame, then {@link #take}. */
    int wants(List<Shots.Shot> shots) {
        for (Shots.Shot s : shots) {
            Shown have = all.computeIfAbsent(s.first(), k -> new Shown());
            int sum = sum(s);
            have.number = s.number();
            for (int i = 0; i < (s.still() ? 1 : 2); i++) {
                if (have.cell[i] >= 0 && have.sum[i] == sum) continue;
                Take t = new Take(s.first(), i == 1, moment(s, i == 1), sum);
                if (!t.equals(wants)) {
                    wants = t;
                    since = 0;
                }
                return t.time;
            }
        }
        wants = null;
        return -1;
    }

    /** What is on the screen now is the moment asked for: keeps it. */
    void take() {
        if (wants == null || ++since <= WAIT) return;
        Shown s = all.get(wants.first);
        int i = wants.end ? 1 : 0;
        if (s.cell[i] < 0) s.cell[i] = room();
        s.sum[i] = wants.sum;
        copy(s.cell[i]);
        wants = null;
    }

    /** Pictures are not taken any more until something changes: the scene plays, or something is pulled. */
    void rest() {
        wants = null;
    }

    private void copy(int cell) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (sheet == null) {
            sheet = new TextureTarget(ACROSS * WIDE, DOWN * TALL, false, Minecraft.ON_OSX);
            sheet.setFilterMode(GL11.GL_LINEAR);
        }
        int x = cell % ACROSS * WIDE, y = cell / ACROSS * TALL;
        // the middle of the screen in the shape of a film
        int w = Math.min(main.width, main.height * 16 / 9), h = w * 9 / 16;
        int x0 = (main.width - w) / 2, y0 = (main.height - h) / 2;
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sheet.frameBufferId);
        GlStateManager._glBlitFrameBuffer(
                x0, y0, x0 + w, y0 + h, x, y, x + WIDE, y + TALL, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        main.bindWrite(false);
    }

    /** Draws the picture of a shot, cut off at {@code x1}; false when there is none yet. */
    boolean draw(GuiGraphics g, Shots.Shot s, boolean end, int x0, int y0, int x1, int y1) {
        Shown have = all.get(s.first());
        if (sheet == null || have == null) return false;
        int cell = have.cell[end && have.cell[1] >= 0 ? 1 : 0];
        if (cell < 0) return false;
        g.flush();
        float part = Math.min(1, (x1 - x0) / ((y1 - y0) * 16 / 9f));
        float u0 = (cell % ACROSS) / (float) ACROSS, u1 = u0 + part / ACROSS;
        float v0 = (cell / ACROSS) / (float) DOWN, v1 = v0 + 1f / DOWN; // counted from below
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, sheet.getColorTextureId());
        RenderSystem.disableBlend();
        var m = g.pose().last().pose();
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(m, x0, y1, 0).setUv(u0, v0);
        b.addVertex(m, x1, y1, 0).setUv(u1, v0);
        b.addVertex(m, x1, y0, 0).setUv(u1, v1);
        b.addVertex(m, x0, y0, 0).setUv(u0, v1);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableBlend();
        return true;
    }

    @Override
    public void close() {
        if (sheet != null) sheet.destroyBuffers();
        sheet = null;
        all.clear();
    }
}
