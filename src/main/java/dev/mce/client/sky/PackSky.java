package dev.mce.client.sky;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.SkyEvent;
import dev.mce.compat.ShaderPacks;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Skies of the mod inside a shader pack (D193): they are painted once the pack is done with its own sky and before its last
 * passes, so its glow, its rays, its colours and its smoothing lie over them as over the rest of the world.
 *
 * <p>The painters know nothing of it. They paint on the picture as the screen would show it, and it goes back in the way
 * the pack keeps it.
 */
public final class PackSky {
    static ShaderInstance tone;

    /** As near as the hand. */
    private static final double COVER = 0.5;

    private static final float VEIL = 0.35f;

    private static RenderTarget layer;
    /** Only while the pack waits for us, on the thread that draws. */
    private static boolean waits, painted, ends, last, covered;

    private static int scene;
    /** When the pack has last called: another Iris may not do it. */
    private static long called = -1000;

    /** How the world is seen in this frame; the pack may turn it back before its last passes. */
    private static final Matrix4f SEEN = new Matrix4f();

    private static RenderLevelStageEvent view;

    private PackSky() {}

    /** Whether skies go through the pack that is on; with one whose colours are not known they lie over the finished picture. */
    public static boolean on() {
        return Util.getMillis() - called < 1000 && tone != null && ShaderPacks.on() && ShaderPacks.tone() != null;
    }

    /** The pack has painted its sky and what is solid; what one sees through comes after it. */
    public static void behind() {
        Minecraft mc = Minecraft.getInstance();
        called = Util.getMillis();
        if (mc.level == null || !on()) return;
        view = view(mc);
        SEEN.set(view.getProjectionMatrix()).mul(view.getModelViewMatrix());
        waits = true;
        painted = false;
        scene = 0;
        try {
            scene = bind();
            if (scene == 0) return;
            // painters turn their picture themselves, as right after the sky of the game
            RenderSystem.getModelViewStack().pushMatrix().identity();
            RenderSystem.applyModelViewMatrix();
            try {
                NeoForge.EVENT_BUS.post(new SkyEvent.Paint(view));
            } finally {
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
            if (painted) {
                bind();
                lay(layer.getColorTextureId(), layer.getDepthTextureId(), 1);
            }
            SkyHaze.draw(SEEN, PackSky::bind, true, false);
        } finally {
            waits = false;
            back(mc);
        }
    }

    /** Right before the last passes: what one sees through has been painted since. */
    public static void before() {
        Minecraft mc = Minecraft.getInstance();
        last = true;
        if (mc.level == null || !on() || scene == 0) return;
        SkyHaze.draw(SEEN, PackSky::bind, true, true);
        ends = true;
        try {
            NeoForge.EVENT_BUS.post(new SkyEvent.Done(view));
        } finally {
            ends = false;
        }
        SkyEvent.Haze a = NeoForge.EVENT_BUS.post(new SkyEvent.Haze());
        if (painted && (a.air == null || a.much > 0.5f)) cover();
        back(mc);
    }

    /** The whole picture is done, the pack too. */
    static void done() {
        last = false;
        if (!covered) return;
        covered = false;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        main.copyDepthFrom(layer);
        main.bindWrite(false);
    }

    /** Whether the picture is one of a pack that has only its last passes before it. */
    public static boolean ends() {
        return ends;
    }

    /**
     * How much the sun of the pack is behind clouds because a scene has its own sky. The world keeps some of its light and
     * shadows; the last passes would draw its rays over the sky of the scene, so they are told that it rains.
     */
    public static float clouds() {
        if (!on()) return 0;
        SkyEvent.Haze a = NeoForge.EVENT_BUS.post(new SkyEvent.Haze());
        return a.air == null ? 0 : a.much * (last ? ShaderPacks.tone().still() : VEIL);
    }

    /** Binds the picture of the world inside the pack; 0 when there is none. */
    public static int bind() {
        return ShaderPacks.bind();
    }

    /** Lays the picture of the pack into another one, in the colours of the screen. */
    public static void picture(RenderTarget to) {
        int from = bind();
        to.bindWrite(true);
        lay(from, to.getDepthTextureId(), 2);
    }

    /**
     * The sun of the pack is behind the sky that was painted: without this it would shine through, and walls would be grey
     * from its rays. What is as near as the hand gets none, so for its last passes all is there; {@link #done} puts it back.
     */
    private static void cover() {
        layer.copyDepthFrom(Minecraft.getInstance().getMainRenderTarget());
        if (bind() == 0) return;
        covered = true;
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        GL11.glDepthRange(COVER, COVER);
        tone.setSampler("From", layer.getColorTextureId());
        tone.setSampler("Depth", layer.getDepthTextureId());
        tone.safeGetUniform("Part").set(2f);
        SkyPainter.over(tone);
        GL11.glDepthRange(0, 1);
        RenderSystem.colorMask(true, true, true, true);
    }

    /** The first one who paints gets the picture as it is so far. */
    static void open() {
        if (!waits) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (!painted) {
            painted = true;
            if (layer == null) wide(layer = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX));
            if (layer.width != main.width || layer.height != main.height) {
                layer.resize(main.width, main.height, Minecraft.ON_OSX);
                wide(layer);
            }
            layer.copyDepthFrom(main);
            layer.bindWrite(false);
            float[] was = RenderSystem.getShaderColor().clone();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            boolean blends = GL11.glIsEnabled(GL11.GL_BLEND);
            lay(scene, layer.getDepthTextureId(), 0);
            if (blends) RenderSystem.enableBlend();
            RenderSystem.setShaderColor(was[0], was[1], was[2], was[3]);
        }
        layer.bindWrite(false);
    }

    /** Bright places are brighter than white in a pack: eight bits would make steps of them. */
    private static void wide(RenderTarget t) {
        GlStateManager._bindTexture(t.getColorTextureId());
        GL11.glTexImage2D(
                GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, t.width, t.height, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (java.nio.ByteBuffer) null);
        GlStateManager._bindTexture(0);
    }

    private static void lay(int from, int depth, float part) {
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        ShaderInstance s = tone;
        s.setSampler("From", from);
        s.setSampler("Depth", depth);
        s.safeGetUniform("Part").set(part);
        tone(s, true);
        SkyPainter.over(s);
    }

    /** Tells a shader with {@code tone.glsl} whether it draws inside a pack. */
    public static void tone(ShaderInstance s, boolean inside) {
        ShaderPacks.Tone t = inside ? ShaderPacks.tone() : null;
        s.safeGetUniform("Tone").set(t == null ? 0f : t.bright(), t == null ? 2f : t.power());
    }

    /** As the pack has left it. */
    private static void back(Minecraft mc) {
        mc.getMainRenderTarget().bindWrite(false);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    private static RenderLevelStageEvent view(Minecraft mc) {
        return new RenderLevelStageEvent(
                RenderLevelStageEvent.Stage.AFTER_SKY,
                mc.levelRenderer,
                new PoseStack(),
                new Matrix4f(RenderSystem.getModelViewMatrix()),
                new Matrix4f(RenderSystem.getProjectionMatrix()),
                mc.levelRenderer.getTicks(),
                mc.getTimer(),
                mc.gameRenderer.getMainCamera(),
                mc.levelRenderer.getFrustum());
    }
}
