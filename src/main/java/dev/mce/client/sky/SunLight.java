package dev.mce.client.sky;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.mce.client.light.BodyBoxes;
import dev.mce.client.light.SunGrid;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * The sun shines on the land (D212): through leaves, windows and fences, past bodies, softer the farther a shadow falls,
 * and as rays in the air. All of it is counted over the finished picture, nothing is drawn a second time.
 */
public final class SunLight {
    private static ShaderInstance shader, lay;
    private final SunGrid grid = new SunGrid();
    private final BodyBoxes bodies = BodyBoxes.get();
    private final DayMaps maps;
    private RenderTarget rays, half;

    SunLight(DayMaps maps) {
        this.maps = maps;
    }

    static void register(RegisterShadersEvent e) {
        try {
            var from = e.getResourceProvider();
            e.registerShader(new ShaderInstance(from, id("sun"), DefaultVertexFormat.POSITION), s -> shader = s);
            e.registerShader(new ShaderInstance(from, id("sun_lay"), DefaultVertexFormat.POSITION), s -> lay = s);
        } catch (IOException x) {
            throw new IllegalStateException("The shader of the sun is missing", x);
        }
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", name);
    }

    /** Whether this one has a shadow of its own form, so the round spot under it is not wanted. */
    public static boolean throwsOwn(Entity e) {
        return BodyBoxes.has(e);
    }

    /** Whether there may be water to be seen: some around, or the eye is high over the sea. */
    boolean wet(ClientLevel level, Vec3 eye) {
        return grid.water() || eye.y > level.getSeaLevel() + 56;
    }

    void tick(ClientLevel level, Vec3 eye) {
        grid.tick(level, eye);
    }

    /** Where the eye is among the blocks and under the clouds, for a shader with blocks.glsl. */
    void place(ShaderInstance s, RenderLevelStageEvent e, DayAir air, RenderTarget deep, double drift, float much) {
        Vec3 eye = e.getCamera().getPosition();
        s.safeGetUniform("Back").set(DaySky.seen(e).invert());
        s.safeGetUniform("SunAt").set(air.sun());
        s.safeGetUniform("Clouds").set(air.clouds());
        s.safeGetUniform("Eye").set((float) Mth.positiveModulo(eye.x, 256), (float) eye.y, (float) Mth.positiveModulo(eye.z, 256));
        s.safeGetUniform("Drift").set((float) Mth.positiveModulo(eye.x + drift, 4608), (float) (eye.y - DaySky.UNDER), (float) Mth.positiveModulo(eye.z, 4608));
        s.safeGetUniform("Far").set(Minecraft.getInstance().gameRenderer.getRenderDistance());
        s.safeGetUniform("Roof").set((float) maps.roof());
        s.safeGetUniform("Much").set(much);
        grid.bind(s, eye);
        s.setSampler("Heaps", maps.heaps());
        s.setSampler("Ground", maps.land());
        s.setSampler("Depth", deep.getDepthTextureId());
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
    }

    private ShaderInstance common(RenderLevelStageEvent e, DayAir air, RenderTarget deep, double drift, float much, float part) {
        ShaderInstance s = part == 0 || part == 2 ? lay : shader;
        place(s, e, air, deep, drift, much);
        s.safeGetUniform("Bright").set(air.bright());
        s.safeGetUniform("Shade").set(air.shade());
        // rays are of the morning and the evening
        s.safeGetUniform("Beam").set(new Vector3f(air.beam()).mul(0.55f * air.dawn()));
        s.safeGetUniform("Count").set((float) bodies.count());
        s.safeGetUniform("Part").set(part);
        ClientLevel level = Minecraft.getInstance().level;
        s.safeGetUniform("Time").set((float) (level.getGameTime() % 24000) + e.getPartialTick().getGameTimeDeltaPartialTick(false));
        s.setSampler("Bodies", bodies.texture());
        s.setSampler("Half", half == null ? 0 : half.getColorTextureId());
        s.setSampler("Rays", rays == null ? 0 : rays.getColorTextureId());
        return s;
    }

    private static RenderTarget small(RenderTarget had, RenderTarget main, int by, int filter) {
        int w = Math.max(1, Math.ceilDiv(main.width, by)), h = Math.max(1, Math.ceilDiv(main.height, by));
        if (had != null && had.width == w && had.height == h) return had;
        if (had == null) had = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        else had.resize(w, h, Minecraft.ON_OSX);
        had.setFilterMode(filter);
        return had;
    }

    void land(RenderLevelStageEvent e, DayAir air, RenderTarget deep, ClientLevel level, double drift, float much) {
        if (air.shade().x > 0.995f) return; // it rains, or the sun is just at the rim
        Vec3 eye = e.getCamera().getPosition();
        bodies.look(level, eye, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ShaderInstance s;
        boolean beams = air.beam().length() > 0.02f && air.dawn() > 0.03f && air.sun().y > 0;
        if (beams) {
            rays = small(rays, main, 4, GL11.GL_LINEAR);
            rays.bindWrite(true);
            s = common(e, air, deep, drift, much, 1);
            RenderSystem.disableBlend();
            SkyPainter.over(s);
            main.bindWrite(true);
        }
        half = small(half, main, 2, GL11.GL_NEAREST);
        half.bindWrite(true);
        s = common(e, air, deep, drift, much, 3);
        RenderSystem.disableBlend();
        SkyPainter.over(s);
        main.bindWrite(true);
        s = common(e, air, deep, drift, much, 0);
        RenderSystem.blendFuncSeparate(SourceFactor.DST_COLOR, DestFactor.SRC_COLOR, SourceFactor.ZERO, DestFactor.ONE);
        SkyPainter.over(s);
        if (!beams) return;
        s = common(e, air, deep, drift, much, 2);
        RenderSystem.blendFuncSeparate(SourceFactor.ONE, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);
        SkyPainter.over(s);
    }
}
