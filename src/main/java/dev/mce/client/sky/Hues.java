package dev.mce.client.sky;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.mce.client.SkyEvent;
import dev.mce.data.model.Show;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/** Lays the colours of a story over the world and the hand, under everything on the screen (D213). */
public final class Hues {
    /** How bright, how deep, how rich, how warm, how grey its black is, how dark its rim; the colour of dark and of light. */
    private record Mix(float bright, float contrast, float colour, float warm, float lift, float rim, int dark, int light) {}

    private static ShaderInstance shader;
    private final Copy copy = new Copy();
    private Show.Hue wish = new Show.Hue(Show.Tone.GAME, 0, 0, 0, 0);
    /** What is there now; it goes slowly to what is wished. */
    private final float[] now = new float[12];

    private long last;

    public static void register(RegisterShadersEvent e) {
        try {
            var id = ResourceLocation.fromNamespaceAndPath("mce", "hue");
            e.registerShader(new ShaderInstance(e.getResourceProvider(), id, DefaultVertexFormat.POSITION), s -> shader = s);
        } catch (IOException x) {
            throw new IllegalStateException("The shader of colours is missing", x);
        }
    }

    private static Mix mix(Show.Tone t) {
        return switch (t) {
            case GAME -> new Mix(0, 0, 0, 0, 0, 0, 0xFFFFFF, 0xFFFFFF);
            case FILM -> new Mix(0.24f, 0.30f, 0.10f, 0.05f, 0.004f, 0.10f, 0xEAF2FF, 0xFFFDF8);
            case WARM -> new Mix(0.24f, 0.26f, 0.12f, 0.62f, 0.008f, 0.12f, 0xFAF0F2, 0xFFF6E2);
            case COLD -> new Mix(0.20f, 0.30f, -0.14f, -0.55f, 0.008f, 0.14f, 0xDCEAFF, 0xF4FAFF);
            case RICH -> new Mix(0.28f, 0.42f, 0.34f, 0.12f, 0, 0.10f, 0xE8F0FF, 0xFFFBF0);
            case SOFT -> new Mix(0.26f, 0.04f, -0.10f, 0.16f, 0.045f, 0, 0xF6F4FF, 0xFFFAF2);
            case DARK -> new Mix(-0.22f, 0.44f, -0.22f, -0.18f, 0, 0.34f, 0xDCE6F8, 0xFFFAF2);
            case OLD -> new Mix(0.10f, 0.12f, -0.42f, 0.55f, 0.05f, 0.24f, 0xFFF2E2, 0xFFF4DC);
        };
    }

    /** @param wish null: the colours of the game */
    public void wish(Show.Hue wish) {
        this.wish = wish == null ? new Show.Hue(Show.Tone.GAME, 0, 0, 0, 0) : wish;
    }

    /** @return whether there is anything to be done */
    private boolean go() {
        Mix m = mix(wish.tone());
        Vector3f d = DayAir.rgb(m.dark), l = DayAir.rgb(m.light);
        float[] to = {
            m.bright + (float) wish.bright() * 0.9f, m.contrast + (float) wish.contrast() * 0.8f, m.colour + (float) wish.colour() * 0.8f,
            m.warm + (float) wish.warm(), m.lift, m.rim, d.x - 1, d.y - 1, d.z - 1, l.x - 1, l.y - 1, l.z - 1
        };
        long time = System.nanoTime();
        float k = last == 0 ? 1 : 1 - (float) Math.exp(-(time - last) / 0.4e9);
        last = time;
        float any = 0;
        for (int i = 0; i < to.length; i++) {
            now[i] += (to[i] - now[i]) * k;
            any = Math.max(any, Math.abs(now[i]));
        }
        return any > 0.003f;
    }

    public void draw() {
        if (shader == null || !go() || SkyStage.packed()) return;
        SkyEvent.Haze other = NeoForge.EVENT_BUS.post(new SkyEvent.Haze()); // a scene with its own air has its own colours
        float much = other.air == null ? 1 : 1 - Mth.clamp(other.much, 0, 1);
        if (much <= 0.01f) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ShaderInstance s = shader;
        s.setSampler("Picture", copy.of(main).getColorTextureId());
        String[] names = {"Bright", "Contrast", "Colour", "Warm", "Lift", "Rim"};
        for (int i = 0; i < names.length; i++) s.safeGetUniform(names[i]).set(now[i]);
        s.safeGetUniform("Dark").set(1 + now[6], 1 + now[7], 1 + now[8]);
        s.safeGetUniform("Light").set(1 + now[9], 1 + now[10], 1 + now[11]);
        s.safeGetUniform("Much").set(much);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        SkyPainter.over(s);
        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
    }
}
