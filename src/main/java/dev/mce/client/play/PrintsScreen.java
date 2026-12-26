package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.MceSounds;
import dev.mce.client.SkinEvent;
import dev.mce.client.ui.Ui;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * What was before (D134): a darkroom with a red lamp. Pictures of what the player has seen hang on a string and come out on the
 * paper while one looks; the last one is where the player is now.
 */
final class PrintsScreen extends ReelScreen {
    private static final int GO = 30, FIRST = 52, COMES = 34, INTO = 30, BACK = 14, INK = 0xFF2A1A1C;
    private static final float PAPER_R = 0.93f, PAPER_G = 0.86f, PAPER_B = 0.76f;
    private static ShaderInstance shader;

    private static final class Print {
        String words, wanted;
        ResourceLocation texture;
    }

    private final List<Print> prints = new ArrayList<>();
    private final List<DynamicTexture> own = new ArrayList<>();
    private final String title;

    PrintsScreen(PlayTools tools, JsonObject o, Runnable done) {
        super(Component.translatable("mce.play.previously"), done);
        JsonArray all = o.getAsJsonArray("moments");
        title = o.has("title") ? tools.text().apply(o.get("title").getAsString()) : I18n.get("mce.play.previously");
        stops.add(new Stop(0, 0, 0, FIRST));
        for (int i = 0; i < all.size(); i++) {
            JsonObject m = all.get(i).getAsJsonObject();
            Print p = new Print();
            p.words = tools.text().apply(m.get("text").getAsString());
            p.wanted = m.has("picture") ? m.get("picture").getAsString() : "";
            if (m.has("data")) p.texture = read(m.get("data").getAsString());
            prints.add(p);
            stops.add(new Stop(i + 1, end(), GO, 74 + Math.min(120, p.words.length())));
        }
        MceSounds.play("night_in", 0.9f, 0.4f);
    }

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("mce", "print"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> shader = s);
        } catch (IOException x) {
            shader = null; // the pictures are there at once then
        }
    }

    private ResourceLocation read(String data) {
        try {
            var t = new DynamicTexture(NativeImage.read(
                    new java.io.ByteArrayInputStream(Base64.getDecoder().decode(data))));
            own.add(t);
            return Minecraft.getInstance().getTextureManager().register("mce_print", t);
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    private static ResourceLocation part(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/reel/" + name + ".png");
    }

    @Override
    void sets(int i) {
        if (i > 0) MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 0.8f + 0.04f * i, 0.5f);
    }

    // --- the room ---

    private int wide() {
        return Math.min((int) (width * 0.5), (int) (height * 0.9));
    }

    private int pitch() {
        return wide() + Math.max(70, width / 6);
    }

    private int top() {
        return (int) (height * 0.2);
    }

    /** How far the string hangs down there, in dots from its ends. */
    private double hangs(double x) {
        double part = Math.floorMod((long) Math.floor(x), pitch()) / (double) pitch() * 2 - 1;
        return 7 * (1 - part * part);
    }

    /** How bright the lamp beside a picture is; it flickers when it comes on. */
    private float burns(int k) {
        float t = time - stops.get(k).there() + (k == 0 ? -10 : 16);
        float gone = k + 1 < stops.size() ? Mth.clamp((time - stops.get(k + 1).begins() - 14) / 14, 0, 1) : 0;
        float on = t < 0 ? 0 : t < 3 ? 0.7f : t < 6 ? 0.15f : Math.min(1, 0.5f + (t - 6) / 12);
        return on * (1 - gone) * (0.97f + 0.03f * Mth.sin(time * 0.7f + k));
    }

    @Override
    void paint(GuiGraphics g, float dt, int i) {
        float into = (float) ease((time - end()) / INTO), back = Mth.clamp((time - end() - INTO) / BACK, 0, 1);
        if (prints.isEmpty()) {
            onClose();
            return;
        }
        Print last = prints.get(prints.size() - 1);
        if (time > end() + INTO) { // the picture is where the player is
            if (last.texture != null) {
                g.setColor(1, 1, 1, 1 - back);
                RenderSystem.enableBlend();
                g.blit(last.texture, 0, 0, width, height, 0, 0, 1, 1, 1, 1);
                g.setColor(1, 1, 1, 1);
            } else veil(g, 1 - back);
            if (back >= 1) onClose();
            return;
        }
        double camera = focus() * pitch();
        int w = wide(), h = w * 9 / 16;
        g.pose().pushPose();
        if (into > 0) { // the eye goes into the last one
            float k = (float) Math.pow(width / (double) w, into);
            double mx = width / 2.0, my = top() + 7 + 9 + h / 2.0;
            g.pose().translate(mx, Mth.lerp(into, my, height / 2.0), 0);
            g.pose().scale(k, k, 1);
            g.pose().translate(-mx, -my, 0);
        }
        room(g, camera);
        string(g, camera);
        for (int k = 0; k < stops.size(); k++) {
            double x = width / 2.0 + stops.get(k).x() * pitch() - camera;
            if (x < -pitch() || x > width + pitch()) continue;
            if (k == 0) name(g, x);
            else print(g, prints.get(k - 1), k, x, w, h, into);
            lamp(g, k, x);
        }
        g.pose().popPose();
    }

    private int lampX(double x) {
        return (int) Math.round(x + pitch() / 2.0) - 24;
    }

    private void room(GuiGraphics g, double camera) {
        List<FarRoom.Light> lights = new ArrayList<>();
        for (int k = 0; k < stops.size(); k++) {
            double x = width / 2.0 + stops.get(k).x() * pitch() - camera;
            float on = burns(k);
            if (on < 0.02f || Math.abs(x - width / 2.0) > width * 1.5) continue;
            lights.add(new FarRoom.Light(lampX(x) + 24, 44, width * 0.62, 0.95f, 0.16f, 0.09f).dim(on));
            lights.add(new FarRoom.Light(x, height * 0.42, width * 0.4, 0.2f, 0.05f, 0.035f).dim(on));
        }
        int far = Math.floorMod((int) (camera * 0.6), 24); // the wall is behind and goes slower
        g.pose().pushPose();
        g.pose().translate(-far, 0, 0);
        List<FarRoom.Light> moved = lights.stream()
                .map(l -> new FarRoom.Light(l.x() + far, l.y(), l.far(), l.red(), l.green(), l.blue()))
                .toList();
        FarRoom.blocks(g, "deepslate_bricks", 0, 0, width + 24, height, 1.5f, moved, 0.9);
        g.pose().popPose();
        if (!lights.isEmpty()) FarRoom.dust(g, width, height, lights.get(0), 1);
    }

    private void string(GuiGraphics g, double camera) {
        g.drawManaged(() -> threads(g, camera));
    }

    private void threads(GuiGraphics g, double camera) {
        for (int x = 0; x < width; x += 2) {
            double at = x - width / 2.0 + camera + pitch() / 2.0;
            int y = (int) Math.round(top() - 7 + hangs(at));
            float near = 0.12f;
            for (int k = 0; k < stops.size(); k++) {
                double far = Math.abs(stops.get(k).x() * pitch() + pitch() / 2.0 - at + pitch() / 2.0) / width;
                near = Math.max(near, burns(k) * (float) Math.max(0, 1 - far * 1.5));
            }
            g.fill(x, y, x + 2, y + 2, 0xFF0C0508);
            g.fill(x, y, x + 2, y + 1, color(0.72f * near, 0.36f * near, 0.3f * near));
        }
    }

    private void lamp(GuiGraphics g, int k, double x) {
        float on = burns(k);
        int left = lampX(x);
        RenderSystem.enableBlend();
        FarLook.glow(g, left + 24, 40, 88, 0xFFFF3A20, on * 0.5f);
        g.fill(left + 23, -20, left + 26, 2, 0xFF07080E);
        float dim = 0.3f + 0.7f * on;
        g.setColor(dim, dim * (0.62f + 0.2f * on), dim * (0.62f + 0.15f * on), 1);
        g.blit(part("lamp"), left, 0, 0, 0, 48, 62, 48, 62);
        if (on > 0.02f) {
            RenderSystem.enableBlend();
            g.setColor(1, 1, 1, on);
            g.blit(part("lamp_on"), left, 0, 0, 0, 48, 62, 48, 62);
        }
        g.setColor(1, 1, 1, 1);
    }

    // --- what hangs on the string ---

    private float light(int k) {
        return 0.13f + 0.87f * burns(k);
    }

    /** The paper is brightest where the lamp is and bends a little below; painted once for every size. */
    private void shade(GuiGraphics g, int x, int y, int w, int h, float much) {
        ResourceLocation id = shades.computeIfAbsent(w << 16 | h, k -> shade(w, h));
        g.pose().pushPose();
        g.pose().translate(0, 0, 1);
        g.enableScissor(x, y, x + w, y + h);
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, much);
        int wide = Mth.positiveCeilDiv(w, CELL) * CELL, high = Mth.positiveCeilDiv(h, CELL) * CELL;
        g.blit(id, x, y, wide, high, 0, 0, 1, 1, 1, 1);
        g.setColor(1, 1, 1, 1);
        g.disableScissor();
        g.pose().popPose();
    }

    private static final int CELL = 4;
    private final Map<Integer, ResourceLocation> shades = new HashMap<>();

    private ResourceLocation shade(int w, int h) {
        NativeImage all = new NativeImage(Mth.positiveCeilDiv(w, CELL), Mth.positiveCeilDiv(h, CELL), false);
        for (int i = 0; i < all.getHeight(); i++)
            for (int k = 0; k < all.getWidth(); k++) {
                int cx = k * CELL, cy = i * CELL;
                double far = Math.hypot((w + 40 - cx) / (double) w, (cy + 60) / (double) h * 0.6);
                double dark = Math.clamp((far - 0.42) * 0.62, 0, 0.62);
                double low = Math.clamp((cy - h * 0.86) / (h * 0.14), 0, 1);
                dark = Math.min(0.7, dark + 0.16 * low * low);
                all.setPixelRGBA(k, i, (int) (255 * dark) << 24 | 0x08042A); // blue comes first here
            }
        var t = new DynamicTexture(all);
        own.add(t);
        return Minecraft.getInstance().getTextureManager().register("mce_shade", t);
    }

    private void sheet(GuiGraphics g, int x, int y, int w, int h, float light) {
        for (int i = 1; i <= 5; i++) g.fill(x + i, y + i + 2, x + w + i, y + h + i + 2, 0x22000000);
        g.fill(
                x,
                y,
                x + w,
                y + h,
                color(
                        PAPER_R * light,
                        PAPER_G * light * (0.8f + 0.13f * light),
                        PAPER_B * light * (0.7f + 0.18f * light)));
        g.fill(x, y, x + w, y + 1, color(light, light * 0.95f, light * 0.86f));
        g.fill(x, y + h - 1, x + w, y + h, color(0.62f * light, 0.46f * light, 0.4f * light));
        g.fill(x + w - 1, y, x + w, y + h, color(0.74f * light, 0.58f * light, 0.5f * light));
    }

    private static int color(float r, float g, float b) {
        return 0xFF000000 | (int) (255 * r) << 16 | (int) (255 * g) << 8 | (int) (255 * b);
    }

    private void pegs(GuiGraphics g, int x, int y, int w, float light) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 2);
        for (int at : new int[] {x + 14, x + w - 31}) {
            g.setColor(light, light * 0.86f, light * 0.8f, 1);
            g.blit(part("peg"), at, y - 17, 0, 0, 17, 30, 17, 30);
            g.setColor(1, 1, 1, 1);
        }
        g.pose().popPose();
    }

    /** The first sheet has only words. */
    private void name(GuiGraphics g, double x) {
        int k = font.width(title) * 3 < wide() - 20 ? 3 : 2;
        int w = wide() + 18, h = wide() * 9 / 16 + 33, left = (int) Math.round(x - w / 2.0), y = top() + 7;
        float light = light(0);
        sheet(g, left, y, w, h, light);
        g.pose().pushPose();
        g.pose().translate((int) (x - font.width(title) * k / 2.0), y + (h - 8 * k) / 2f, 0);
        g.pose().scale(k, k, 1);
        float ink = Mth.clamp((time - 14) / 20, 0, 1);
        g.drawString(font, title, 0, 0, Ui.text(INK, ink), false);
        g.pose().popPose();
        shade(g, left, y, w, h, 1);
        pegs(g, left, y, w, light);
    }

    private void print(GuiGraphics g, Print p, int k, double x, int w, int h, float into) {
        if (p.texture == null && !p.wanted.isEmpty())
            p.texture = NeoForge.EVENT_BUS.post(new SkinEvent(p.wanted)).texture();
        var rows = font.split(Component.literal(p.words), w - 6);
        int left = (int) Math.round(x - w / 2.0) - 9, y = top() + 7;
        float light = Mth.lerp(into, light(k), 1),
                done = Mth.clamp((time - stops.get(k).there() + 8) / COMES, 0, 1);
        sheet(g, left, y, w + 18, h + 9 + Math.max(24, rows.size() * 11 + 12), light);
        picture(g, p.texture, left + 9, y + 9, w, h, done, light, into);
        int line = y + h + 9 + 7;
        for (var row : rows) {
            g.drawString(font, row, left + 9 + (w - font.width(row)) / 2, line, Ui.text(INK, done), false);
            line += 11;
        }
        shade(g, left, y, w + 18, h + 9 + Math.max(24, rows.size() * 11 + 12), 1 - into);
        pegs(g, left, y, w + 18, light(k));
    }

    private void picture(
            GuiGraphics g, ResourceLocation id, int x, int y, int w, int h, float done, float light, float into) {
        if (id == null) {
            g.fill(x, y, x + w, y + h, color(0.1f * light, 0.06f * light, 0.07f * light));
            return;
        }
        g.flush();
        float green = light * Mth.lerp(into, 0.9f, 1), blue = light * Mth.lerp(into, 0.82f, 1);
        if (shader != null) {
            shader.safeGetUniform("Done").set(done);
            shader.safeGetUniform("Paper").set(PAPER_R * 0.96f, PAPER_G * 0.94f, PAPER_B * 0.94f);
            RenderSystem.setShader(() -> shader);
        } else RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, id);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        var at = g.pose().last().pose();
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(at, x, y + h, 0).setUv(0, 1).setColor(light, green, blue, 1);
        b.addVertex(at, x + w, y + h, 0).setUv(1, 1).setColor(light, green, blue, 1);
        b.addVertex(at, x + w, y, 0).setUv(1, 0).setColor(light, green, blue, 1);
        b.addVertex(at, x, y, 0).setUv(0, 0).setColor(light, green, blue, 1);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    @Override
    public void removed() {
        super.removed();
        own.forEach(DynamicTexture::close);
        own.clear();
    }
}
