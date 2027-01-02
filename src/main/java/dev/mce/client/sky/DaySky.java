package dev.mce.client.sky;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.mce.client.light.BodyBoxes;
import dev.mce.client.ClearAirEvent;
import dev.mce.client.SkyEvent;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/**
 * The sky of the whole game (D198): its colours by the hour, clouds of blocks, light and shadows of the sun, its glare. It
 * steps aside for a shader pack, for the sky of a scene, under water, and in places that have another sky.
 */
public final class DaySky {
    /**
     * What of it there is; each from 0 to 1.
     *
     * @param sky the colours; without them only the clouds and the light are there
     */
    public record Wish(boolean sky, double clouds, double shadows, double glare, double water) {}

    /** The lowest clouds are as high as those of the game. */
    static final int UNDER = 192;

    private static final ResourceLocation SUN = ResourceLocation.withDefaultNamespace("textures/environment/sun.png");
    private static final ResourceLocation MOON =
            ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");

    private static ShaderInstance shader;
    private final DayMaps maps = new DayMaps();
    private Wish wish;
    private DayAir air;
    private SunLight light;
    private final Water water = new Water();
    private RenderTarget deep;
    private ClientLevel level;
    /** How much of the sun is seen from here, now and before. */
    private float sun, sunWas;

    private float much;

    public static void register(RegisterShadersEvent e) {
        SunLight.register(e);
        Water.register(e);
        Hues.register(e);
        try {
            var id = ResourceLocation.fromNamespaceAndPath("mce", "day");
            e.registerShader(new ShaderInstance(e.getResourceProvider(), id, DefaultVertexFormat.POSITION), s -> shader = s);
        } catch (IOException x) {
            throw new IllegalStateException("The shader of the sky is missing", x);
        }
    }

    /** @param wish null: everything as the game has it */
    public void wish(Wish wish) {
        this.wish = wish;
    }

    private static boolean fits(Minecraft mc) {
        return mc.level != null
                && mc.level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL
                && mc.level.dimensionType().hasSkyLight()
                && !mc.level.dimensionType().hasFixedTime();
    }

    private static boolean blind(Minecraft mc) {
        return mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE
                || mc.player != null
                        && (mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS));
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (wish == null || !fits(mc) || SkyStage.packed()) {
            level = null;
            return;
        }
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        if (wish.shadows > 0 || wish.water > 0) {
            maps.look(mc.level, Mth.floor(eye.x), Mth.floor(eye.z), level != mc.level);
            if (light == null) light = new SunLight(maps);
            light.tick(mc.level, eye);
        }
        level = mc.level;
        sunWas = sun;
        if (air == null || mc.player == null) return;
        Vec3 to = new Vec3(air.sun());
        boolean open = air.sun().y > -0.1
                && mc.level.clip(new ClipContext(eye, eye.add(to.scale(140)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player))
                                .getType()
                        == HitResult.Type.MISS;
        double t = to.y > 0.05 ? (UNDER + 15 - eye.y) / to.y : -1;
        float cloud = t < 0 || t > 1500 ? 0 : maps.over(eye.x + drift(0) + to.x * t, eye.z + to.z * t, air.clouds());
        sun += ((open ? 1 - 0.8f * cloud : 0) - sun) * 0.25f;
    }

    /** The clouds go on slowly; counted anew now and then, or a dot would not know its place any more. */
    private double drift(float partial) {
        return level == null ? 0 : (level.getGameTime() % 921600 + partial) * 0.03;
    }

    /** @return whether something of it is painted in this frame */
    private boolean begin(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (wish == null || shader == null || level != mc.level || level == null || SkyStage.packed() || !fits(mc)) return false;
        if (blind(mc)) return false;
        SkyEvent.Haze other = NeoForge.EVENT_BUS.post(new SkyEvent.Haze());
        much = other.air == null ? 1 : 1 - Mth.clamp(other.much, 0, 1);
        if (much <= 0.01f || NeoForge.EVENT_BUS.post(new ClearAirEvent()).isCanceled()) return false;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        SkyEvent.Clouds there = NeoForge.EVENT_BUS.post(new SkyEvent.Clouds());
        if (there.other) return false;
        boolean clouds = !there.hidden;
        air = DayAir.of(level, e.getCamera().getPosition(), partial, clouds ? wish.clouds : 0, wish.shadows, wish.glare);
        return true;
    }

    private boolean on;
    private boolean asks;

    /** Whether the flat clouds of the game are left out. */
    public boolean instead() {
        return on && !asks && wish.clouds > 0;
    }

    public void stage(RenderLevelStageEvent e) {
        if (e.getStage() == Stage.AFTER_SKY) {
            asks = true; // the others say whether there may be clouds, this one does not
            on = begin(e);
            asks = false;
            BodyBoxes.strong(on && wish.shadows > 0 && light != null ? 1 - air.shade().x : 0);
            if (on && wish.sky) dome(e);
        } else if (!on) return;
        else if (e.getStage() == Stage.AFTER_BLOCK_ENTITIES) land(e);
        else if (e.getStage() == Stage.AFTER_TRANSLUCENT_BLOCKS && wish.water > 0 && light != null && light.wet(level, e.getCamera().getPosition())) {
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            water.draw(e, light, air, deep, drift(partial), level.getGameTime() % 24000 + partial, much * (float) wish.water);
        } else if (e.getStage() == Stage.AFTER_LEVEL) {
            glare(e);
            on = false;
        }
    }

    static Matrix4f seen(RenderLevelStageEvent e) {
        return new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
    }

    private void common(RenderLevelStageEvent e, float part) {
        ShaderInstance s = shader;
        Vec3 eye = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        s.safeGetUniform("Back").set(seen(e).invert());
        SkyPainter.color(s, "Low", air.low());
        SkyPainter.color(s, "Middle", air.middle());
        SkyPainter.color(s, "High", air.high());
        SkyPainter.color(s, "Glow", air.glow());
        SkyPainter.color(s, "Cloud", air.cloud());
        SkyPainter.color(s, "Dim", air.dim());
        s.safeGetUniform("GlowAt").set(air.sun());
        s.safeGetUniform("SunAt").set(air.sun());
        s.safeGetUniform("Bright").set(part == 0 ? new Vector3f(1) : air.bright());
        s.safeGetUniform("Beam").set(new Vector3f(air.beam()).mul(Mth.lerp(partial, sunWas, sun)));
        s.safeGetUniform("Clouds").set(air.clouds());
        s.safeGetUniform("Stars").set(air.stars());
        s.safeGetUniform("Mist").set(air.mist());
        double drift = drift(partial);
        s.safeGetUniform("Drift").set((float) Mth.positiveModulo(eye.x + drift, 4608), (float) (eye.y - UNDER), (float) Mth.positiveModulo(eye.z, 4608));
        s.safeGetUniform("Time").set((float) (level.getGameTime() % 24000) + partial);
        s.safeGetUniform("Far").set(Minecraft.getInstance().gameRenderer.getRenderDistance());
        int phase = level.getMoonPhase();
        s.safeGetUniform("Phase").set(phase % 4 / 4f, phase / 4 % 2 / 2f);
        s.safeGetUniform("Part").set(part);
        s.safeGetUniform("Much").set(much);
        s.setSampler("Heaps", maps.heaps());
        s.setSampler("Depth", deep == null ? 0 : deep.getDepthTextureId());
        s.setSampler("SunPic", Minecraft.getInstance().getTextureManager().getTexture(SUN));
        s.setSampler("MoonPic", Minecraft.getInstance().getTextureManager().getTexture(MOON));
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
    }

    static void done() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
    }

    private void dome(RenderLevelStageEvent e) {
        common(e, 0);
        RenderSystem.defaultBlendFunc();
        SkyPainter.over(shader);
        done();
    }

    private void land(RenderLevelStageEvent e) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (deep == null) deep = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (deep.width != main.width || deep.height != main.height) deep.resize(main.width, main.height, Minecraft.ON_OSX);
        deep.copyDepthFrom(main);
        main.bindWrite(false);
        if (wish.shadows > 0 && light != null) {
            light.land(e, air, deep, level, drift(e.getPartialTick().getGameTimeDeltaPartialTick(false)), much);
        }
        if (wish.sky || air.clouds() > 0) {
            common(e, 2);
            if (!wish.sky) shader.safeGetUniform("Far").set(1e7f); // the haze has the colour of this sky
            RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ZERO, DestFactor.ONE); // what shines by itself keeps its mark
            SkyPainter.over(shader);
        }
        done();
    }

    /** The sun shines into the eye: rays past what stands before it, and squares as a lens leaves them. */
    private void glare(RenderLevelStageEvent e) {
        if (wish.glare <= 0 || sun < 0.01f || deep == null || air.beam().length() < 0.01f) return;
        Vector4f at = seen(e).transform(new Vector4f(air.sun(), 0));
        if (at.w <= 0) return;
        float x = at.x / at.w * 0.5f + 0.5f, y = at.y / at.w * 0.5f + 0.5f;
        float near = DayAir.smooth(0.9f, 0.45f, Math.max(Math.abs(x - 0.5f), Math.abs(y - 0.5f)));
        if (near <= 0) return;
        common(e, 3);
        shader.safeGetUniform("Spot").set(x, y);
        shader.safeGetUniform("Aspect").set(deep.width / (float) deep.height);
        shader.safeGetUniform("Much").set(much * near);
        RenderSystem.blendFuncSeparate(SourceFactor.ONE, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);
        SkyPainter.over(shader);
        done();
    }

    /** Where the game ends the land it goes over into this sky. */
    public void fogColor(ViewportEvent.ComputeFogColor e) {
        Minecraft mc = Minecraft.getInstance();
        if (wish == null || !wish.sky || air == null || level != mc.level || SkyStage.packed() || !fits(mc) || blind(mc)) return;
        Vector3f c = DayAir.rgb(air.low());
        float g = (float) Math.pow(Math.max(0, new Vector3f(e.getCamera().getLookVector()).dot(air.sun())), 7) * 0.30f;
        c.add(DayAir.rgb(air.glow()).mul(g));
        e.setRed(Math.min(1, c.x));
        e.setGreen(Math.min(1, c.y));
        e.setBlue(Math.min(1, c.z));
    }

    /** Morning and evening colour everything the sky lights. */
    public void light(SkyEvent.Light e) {
        if (wish == null || !wish.sky || air == null || level == null || SkyStage.packed() || e.much > 0) return;
        e.color.set(1, 0.86f, 0.74f);
        e.much = air.dawn() * (1 - air.mist()) * 0.45f;
    }
}
