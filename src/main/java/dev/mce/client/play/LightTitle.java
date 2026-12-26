package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.MceServices;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** Large words of metal in the dark; the light of the moth goes past behind them and falls through (D134). */
final class LightTitle {
    /** Words of this width still have large letters in one line. */
    static final int WHOLE = 128;

    private static final int ROW = 11;
    private static ShaderInstance shader;

    private final DynamicTexture ink;
    private final int wide, high, tone;
    private final String sub;
    private double moth = Double.NaN;

    LightTitle(JsonObject look, List<boolean[][]> rows, String sub) {
        this.sub = sub;
        wide = Relief.widest(rows);
        high = rows.size() * ROW;
        NativeImage image = new NativeImage(wide, high, true);
        for (int k = 0; k < rows.size(); k++) {
            boolean[][] row = rows.get(k);
            int left = (wide - row[0].length + 1) / 2;
            for (int y = 0; y < ROW; y++)
                for (int x = 0; x < row[y].length; x++)
                    if (row[y + 1 < row.length ? y + 1 : y][x] && left + x < wide)
                        image.setPixelRGBA(left + x, k * ROW + y, -1);
        }
        ink = new DynamicTexture(image);
        boolean own = look != null && look.has("letters");
        WallLook l = WallLook.of(look);
        tone = own || !MceServices.look().style().id().equals("moth")
                ? WallStage.tone(WallMesh.sprites(l.wall(), l.letters(), l.frame())[Relief.LETTER])
                : Tint.TITLES_LIGHT.now();
    }

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("mce", "title"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> shader = s);
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("mce", "wing"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> {});
            var room = ResourceLocation.fromNamespaceAndPath("mce", "room");
            e.registerShader(
                    new ShaderInstance(e.getResourceProvider(), room, DefaultVertexFormat.POSITION_TEX), s -> {});
            for (String name : List.of("pane", "pool", "deep")) // of the hall of the skills
                e.registerShader(
                        new ShaderInstance(
                                e.getResourceProvider(),
                                ResourceLocation.fromNamespaceAndPath("mce", name),
                                name.equals("pane") ? DefaultVertexFormat.BLOCK : DefaultVertexFormat.POSITION),
                        s -> {});
        } catch (IOException x) {
            shader = null; // only the lines below are seen then
        }
    }

    void gone() {
        ink.close();
    }

    /** How large a dot of the letters is, so that they fill most of the window. */
    private int dot(int width, int height) {
        return Mth.clamp((int) Math.min(width * 0.8 / wide, height * 0.3 / high), 1, 12);
    }

    /**
     * @param way of the light along the words, 0 to 1
     * @param shown 0: the world is seen
     * @param words how well the small line is seen
     */
    void draw(GuiGraphics g, float way, float bright, float shown, float words) {
        int width = g.guiWidth(), height = g.guiHeight(), dot = dot(width, height);
        int left = (width - wide * dot) / 2, top = (int) (height * 0.47 - high * dot / 2.0);
        double t = HeroFigure.ticks(), end = Math.min(width - 34, left + wide * dot + 4);
        double x = Mth.lerp(way, -40, end), y = top - 8 - 12 * Math.sin(Math.PI * Math.min(1, way * 1.05));
        x += Math.sin(t / 17) * 3 * way;
        y += Math.sin(t / 11) * 3;
        double open = 1 + 0.9 * ReelScreen.ease((way - 0.7) / 0.3);
        if (shader != null) dark(g, left, top, dot, x, y, bright, (float) open, shown);
        else g.fill(0, 0, width, height, Ui.fade(Tint.REEL_DARK.now(), shown));
        FarRoom.dust(
                g,
                width,
                height,
                new FarRoom.Light(
                        x, y, height * 0.6, (tone >> 16 & 255) / 255f, (tone >> 8 & 255) / 255f, (tone & 255) / 255f),
                shown * bright);
        boolean right = Double.isNaN(moth) || x >= moth || way >= 1;
        moth = x;
        if (tone == Tint.TITLES_LIGHT.now()) MothPicture.draw(g, x, y, right, shown * Math.min(1, bright), 0);
        // the small line comes only when the moth is past it
        int most = (int) (width * 0.62), half = Math.min(most, Minecraft.getInstance().font.width(sub)) / 2;
        double past = Math.max((x - width / 2.0 - half - 16) / 26, (way - 0.92) / 0.08);
        small(g, width / 2, top, most, words * shown * (float) Mth.clamp(past, 0, 1));
    }

    private void small(GuiGraphics g, int middle, int top, int most, float alpha) {
        if (sub.isEmpty() || alpha < 0.03f) return;
        var font = Minecraft.getInstance().font;
        var rows = font.split(Component.literal(sub), most);
        int y = top - 14 - rows.size() * 12;
        for (var row : rows) {
            Game.words(g, font, row, middle - font.width(row) / 2, y, Ui.text(Game.calm(), alpha));
            y += 12;
        }
    }

    private void dark(
            GuiGraphics g, int left, int top, int dot, double x, double y, float bright, float open, float shown) {
        g.flush();
        int width = g.guiWidth(), height = g.guiHeight();
        shader.safeGetUniform("Size").set((float) width, (float) height);
        shader.safeGetUniform("Letters").set((float) left, (float) top, (float) wide, (float) high);
        shader.safeGetUniform("Dot").set((float) dot);
        shader.safeGetUniform("Light").set((float) x, (float) y, bright, open);
        shader.safeGetUniform("Tint").set((tone >> 16 & 255) / 255f, (tone >> 8 & 255) / 255f, (tone & 255) / 255f);
        shader.safeGetUniform("Shown").set(shown);
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, ink.getId());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        var at = g.pose().last().pose();
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(at, 0, height, 0).setUv(0, 1).setColor(-1);
        b.addVertex(at, width, height, 0).setUv(1, 1).setColor(-1);
        b.addVertex(at, width, 0, 0).setUv(1, 0).setColor(-1);
        b.addVertex(at, 0, 0, 0).setUv(0, 0).setColor(-1);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
