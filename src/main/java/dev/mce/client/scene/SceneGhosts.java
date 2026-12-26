package dev.mce.client.scene;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.anim.Mannequin;
import dev.mce.client.sky.OwnPaint;
import dev.mce.data.model.Enums;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * Players who take no part in a scene are blue glass in its picture, or not there at all: they are not taken for
 * somebody of the story and hide nobody (D151). Drawn when all other bodies are, so that these are seen through them.
 */
public final class SceneGhosts {
    private static final String SHADER = "mce:ghost";

    private final List<AbstractClientPlayer> glass = new ArrayList<>(), dimmed = new ArrayList<>();
    private final Map<RenderType, RenderType> deep = new HashMap<>(), clear = new HashMap<>();
    private boolean drawing;

    public static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(), ResourceLocation.parse(SHADER), DefaultVertexFormat.NEW_ENTITY),
                    s -> {});
        } catch (IOException x) {
            // then they are not drawn at all
        }
    }

    /** Not the one of the game: with a shader pack it draws when it wants to. */
    private final MultiBufferSource.BufferSource buffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 15));

    private static ShaderInstance shader() {
        return Minecraft.getInstance().gameRenderer.getShader(SHADER);
    }

    void player(RenderPlayerEvent.Pre e, Enums.Others how) {
        if (drawing || how == Enums.Others.SHOW) return;
        if (!(e.getEntity() instanceof AbstractClientPlayer p) || p instanceof Mannequin) return;
        if (p == Minecraft.getInstance().player) {
            if (how == Enums.Others.NOBODY) e.setCanceled(true); // armour is seen on the invisible too
            return;
        }
        e.setCanceled(true);
        if (p.isInvisible()) return;
        p.setInvisible(true); // the game draws no shadow then
        dimmed.add(p);
        if (how == Enums.Others.GHOST && shader() != null) glass.add(p);
    }

    void render(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            dimmed.forEach(p -> p.setInvisible(false));
            dimmed.clear();
        }
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || glass.isEmpty()) return;
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
        List<AbstractClientPlayer> all = List.copyOf(glass);
        OwnPaint.draw(shader(), () -> {
            drawing = true;
            for (AbstractClientPlayer p : all) {
                draw(p, e, buffers, deep, true);
                draw(p, e, buffers, clear, false);
            }
            drawing = false;
        });
        glass.clear();
    }

    /** First only how far away it is, so that no arm is seen through the body, then the glass. */
    private static void draw(
            AbstractClientPlayer p,
            RenderLevelStageEvent e,
            MultiBufferSource.BufferSource buffers,
            Map<RenderType, RenderType> types,
            boolean depth) {
        var all = Minecraft.getInstance().getEntityRenderDispatcher();
        var renderer = all.getRenderer(p);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 at = p.getPosition(partial).subtract(e.getCamera().getPosition()).add(renderer.getRenderOffset(p, partial));
        shader().safeGetUniform("Feet").set((float) at.y);
        shader().safeGetUniform("Time").set((Util.getMillis() % 100000) / 1000f);
        MultiBufferSource only = t -> t.format() == DefaultVertexFormat.NEW_ENTITY
                ? buffers.getBuffer(types.computeIfAbsent(t, x -> new Glass(x, depth)))
                : NOTHING; // no name, no glint
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        renderer.render(p, p.getViewYRot(partial), partial, pose, only, all.getPackedLightCoords(p, partial));
        pose.popPose();
        buffers.endBatch();
    }

    void forget() {
        deep.clear();
        clear.clear();
    }

    /** A usual way of drawing with another shader. */
    private static final class Glass extends RenderType {
        Glass(RenderType of, boolean depth) {
            super(
                    "mce_ghost",
                    of.format(),
                    of.mode(),
                    of.bufferSize(),
                    false,
                    false,
                    () -> {
                        of.setupRenderState();
                        RenderSystem.setShader(SceneGhosts::shader);
                        RenderSystem.enableBlend();
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.depthMask(true);
                        if (depth) RenderSystem.colorMask(false, false, false, false);
                    },
                    () -> {
                        RenderSystem.colorMask(true, true, true, true);
                        RenderSystem.disableBlend();
                        of.clearRenderState();
                    });
        }
    }

    private static final VertexConsumer NOTHING = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };
}
