package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.sky.OwnPaint;
import dev.mce.data.model.Glass.Shows;
import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * Mirrors and windows of the story (D113). What is behind the glass is drawn into a picture as large as the screen, with
 * the same eye, and the glass shows its part of that picture.
 */
final class GlassView extends PlayView {
    private static final double SEEN = 40, LOOKS = 10;
    /** So many are drawn at once, the nearest. */
    private static final int MOST = 3;

    private static ShaderInstance shader;
    private static RenderTarget target;

    private static final class One {
        GlassPane pane;
        GlassFigure figure;
        GlassRoom room;
        boolean fixed, open;
        /** Ticks: what is asked for, and how long it has been. */
        int looks, looked, age;

        String name;
        GlassDeed deed;
    }

    private final PlayTools tools;

    GlassView(PlayTools tools) {
        this.tools = tools;
    }

    private final Map<String, One> all = new HashMap<>();

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("mce", "glass"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> shader = s);
        } catch (IOException x) {
            shader = null; // then without mirrors
        }
    }

    /** The picture behind the glass. */
    static RenderTarget target() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (target == null) target = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (target.width != main.width || target.height != main.height)
            target.resize(main.width, main.height, Minecraft.ON_OSX);
        return target;
    }

    @Override
    void on(JsonObject o) {
        if (!o.has("of")) return;
        String key = o.get("of").getAsString() + " " + o.get("name").getAsString();
        if (o.has("deed") && all.get(key) instanceof One one) one.deed.begins();
        if (!o.get("first").getAsBoolean()) return;
        One was = all.remove(key);
        close(was);
        One one = new One();
        one.name = o.get("name").getAsString();
        one.pane = new GlassPane(o);
        one.figure = new GlassFigure(
                Shows.valueOf(o.get("shows").getAsString().toUpperCase(java.util.Locale.ROOT)),
                text(o, "npc"),
                o.get("late").getAsDouble(),
                text(o, "guest"));
        one.deed = new GlassDeed(tools, one.pane, one.figure, text(o, "does"), tools.text().apply(text(o, "words")), o.has("did") && o.get("did").getAsBoolean());
        one.looks = (int) Math.ceil(o.get("looks").getAsDouble() * 20);
        if (o.has("room")) {
            one.room = GlassRoom.of(o.getAsJsonObject("room")).made();
            one.fixed = true;
            one.open = one.room.open();
        }
        all.put(key, one);
    }

    private static void close(One one) {
        if (one == null) return;
        one.deed.close();
        if (one.room != null) one.room.close();
    }

    private static String text(JsonObject o, String field) {
        return o.has(field) ? o.get(field).getAsString() : "";
    }

    @Override
    void off(JsonObject o) {
        if (!o.has("of")) return;
        close(all.remove(o.get("of").getAsString() + " " + o.get("name").getAsString()));
    }

    @Override
    void reset() {
        all.values().forEach(GlassView::close);
        all.clear();
    }

    String describe() {
        return all.values().stream().anyMatch(o -> o.looked > 0) ? "\nglass looked" : "";
    }

    // --- time ---

    @Override
    void tick(LocalPlayer p, boolean free) {
        for (One one : all.values()) {
            GlassPane g = one.pane;
            double far = g.middle().distanceTo(p.getEyePosition());
            if (far > SEEN) continue;
            boolean looks = g.seenFrom(p.getEyePosition()) && looks(p, g);
            if (g.mirror) one.figure.tick(p, g.out, looks);
            one.deed.tick(p);
            if (!one.fixed && one.age++ % 10 == 0) fresh(one);
            if (one.looks == 0) continue;
            one.looked = looks ? one.looked + 1 : 0;
            if (one.looked < one.looks) continue;
            one.looks = 0;
            JsonObject o = new JsonObject();
            o.addProperty("name", one.name);
            o.addProperty("looked", true);
            send("glass", o);
        }
    }

    private static boolean looks(LocalPlayer p, GlassPane g) {
        Vec3 eye = p.getEyePosition(), at = g.met(eye, p.getLookAngle());
        if (at == null || at.distanceTo(eye) > LOOKS) return false;
        var line = new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p);
        return p.level().clip(line).getLocation().distanceTo(at) < 0.1;
    }

    /** The room is looked at again now and then: a door may be open, a lamp out. */
    private static void fresh(One one) {
        GlassRoom now = GlassRoom.here(one.pane.before());
        if (now.same(one.room)) return;
        if (one.room != null) one.room.close();
        one.room = now.made();
        one.open = now.open();
    }

    // --- the picture ---

    @Override
    void world(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || all.isEmpty() || shader == null) return;
        Vec3 eye = e.getCamera().getPosition();
        var near = all.values().stream()
                .filter(o -> o.room != null
                        && o.pane.middle().distanceTo(eye) < SEEN
                        && e.getFrustum().isVisible(o.pane.box()))
                .sorted(Comparator.comparingDouble(o -> o.pane.middle().distanceTo(eye)))
                .limit(MOST)
                .toList();
        if (near.isEmpty()) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        buffers.endBatch(); // what is still waiting belongs to the world
        for (One one : near) {
            if (one.pane.seenFrom(eye)) {
                behind(one, e, eye, buffers);
                glass(one.pane, eye);
                one.deed.draw(e, eye, buffers);
            } else one.pane.back(new PoseStack(), wood(buffers), eye);
            one.pane.frame(new PoseStack(), wood(buffers), eye);
            buffers.endBatch();
        }
    }

    private static VertexConsumer wood(MultiBufferSource from) {
        return from.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
    }

    private void behind(One one, RenderLevelStageEvent e, Vec3 eye, MultiBufferSource.BufferSource to) {
        Minecraft mc = Minecraft.getInstance();
        GlassPane g = one.pane;
        RenderTarget into = target();
        float[] air = RenderSystem.getShaderFogColor().clone();
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        into.setClearColor(0, 0, 0, 1); // where no sky is seen the far end is dark
        into.clear(Minecraft.ON_OSX);
        into.bindWrite(true);
        if (one.open) sky(e, eye);
        if (one.open && one.room.getBrightness(LightLayer.SKY, g.mouth()) > 11) {
            // out of doors the edge of what is known of the place is lost in the haze
            float far = (float) g.middle().distanceTo(eye);
            RenderSystem.setShaderFogStart(far + 10);
            RenderSystem.setShaderFogEnd(far + 18);
        }
        if (g.mirror) GL11.glFrontFace(GL11.GL_CW); // everything is the other way round
        Matrix4f turn = new Matrix4f(e.getModelViewMatrix()).mul(g.turned());
        Vector3f shift = g.shift(eye, one.room.from);
        one.room.draw(turn, shift, e.getProjectionMatrix(), false);
        PoseStack pose = new PoseStack();
        pose.mulPose(g.place(eye, one.room.from, false));
        one.room.bodies(pose, to);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        AABB box = g.before();
        for (Entity x : mc.level.entitiesForRendering())
            if (x != mc.player && box.contains(x.position())) figure(x, g, eye, false, partial, to);
        if (g.mirror && mc.player != null && !mc.player.isSpectator()) {
            if (one.deed.out()) {} // it is not behind the glass now
            else if (one.figure.real()) figure(mc.player, g, eye, true, partial, to);
            else if (one.figure.body != null) figure(one.figure.body, g, eye, true, partial, to);
            if (one.figure.guest()) figure(one.figure.guest, g, eye, true, 1, to);
            if (one.fixed)
                for (Player x : mc.level.players())
                    if (x != mc.player && x.distanceToSqr(g.at) < 200) figure(x, g, eye, true, partial, to);
        }
        to.endBatch();
        into.bindWrite(false);
        one.room.draw(turn, shift, e.getProjectionMatrix(), true);
        GL11.glFrontFace(GL11.GL_CCW);
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(end);
        RenderSystem.setShaderFogColor(air[0], air[1], air[2], air[3]);
        mc.getMainRenderTarget().bindWrite(true);
    }

    /** From the horizon up to the top; the haze has the colour of the horizon. */
    private static void sky(RenderLevelStageEvent e, Vec3 eye) {
        var level = Minecraft.getInstance().level;
        float part = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 top = level.getSkyColor(eye, part);
        float day = Mth.clamp(Mth.cos(level.getTimeOfDay(part) * Mth.TWO_PI) * 2 + 0.5f, 0, 1);
        int fog = level.getBiome(BlockPos.containing(eye)).value().getFogColor();
        float dim = (0.94f * day + 0.06f) * (1 - level.getRainLevel(part) * 0.4f);
        float[] low = {(fog >> 16 & 255) / 255f * dim, (fog >> 8 & 255) / 255f * dim, (fog & 255) / 255f * dim};
        RenderSystem.setShaderFogColor(low[0], low[1], low[2], 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        double[] high = {-60, 3, 14, 34, 60};
        double[] wide = {60, 60, 56, 40, 0};
        float[] blue = {0, 0, 0.45f, 0.85f, 1};
        for (int ring = 0; ring < 4; ring++)
            for (int i = 0; i < 16; i++)
                for (int c = 0; c < 4; c++) {
                    int r = ring + (c == 0 || c == 3 ? 1 : 0);
                    double a = (i + (c > 1 ? 1 : 0)) * Math.PI / 8;
                    float t = blue[r];
                    b.addVertex((float) (Math.cos(a) * wide[r]), (float) high[r], (float) (Math.sin(a) * wide[r]))
                            .setColor(
                                    Mth.lerp(t, low[0], (float) top.x),
                                    Mth.lerp(t, low[1], (float) top.y),
                                    Mth.lerp(t, low[2], (float) top.z),
                                    1f);
                }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    /** @param own it is in this room, not in the one that is shown */
    private static void figure(
            Entity x, GlassPane g, Vec3 eye, boolean own, float partial, MultiBufferSource.BufferSource to) {
        var all = Minecraft.getInstance().getEntityRenderDispatcher();
        PoseStack pose = new PoseStack();
        pose.mulPose(g.place(eye, x.getPosition(partial), own));
        all.setRenderShadow(false);
        all.render(x, 0, 0, 0, x.getViewYRot(partial), partial, pose, to, all.getPackedLightCoords(x, partial));
        all.setRenderShadow(true);
    }

    private static void glass(GlassPane g, Vec3 eye) {
        OwnPaint.draw(shader, () -> paint(g, eye));
    }

    private static void paint(GlassPane g, Vec3 eye) {
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        shader.safeGetUniform("Size").set((float) g.wide, (float) g.tall);
        shader.safeGetUniform("Glass").set((float) g.glass);
        shader.safeGetUniform("Mirror").set(g.mirror ? 1f : 0f);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        double[][] at = {{0, 1}, {0, 0}, {1, 0}, {1, 1}};
        for (double[] c : at) {
            double x = (c[0] - 0.5) * g.wide, y = c[1] * g.tall;
            Vec3 v = g.at.add(g.right.scale(x)).add(0, y, 0).subtract(eye);
            int light = g.light(x * 0.8, 0.1 + y * 0.8);
            int l = Math.max(LightTexture.block(light), LightTexture.sky(light)) * 17;
            b.addVertex((float) v.x, (float) v.y, (float) v.z)
                    .setUv((float) (c[0] * g.wide), (float) y)
                    .setColor(l, l, l, 255);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
