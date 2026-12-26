package dev.mce.client.sky;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.SkyEvent;
import dev.mce.compat.ShaderPacks;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * When a sky of the mod is painted (D192, D193). Usually right after the sky of the game, and the world is drawn over it. A
 * shader pack puts its own sky there at the end, so with one it is painted after that ({@link PackSky}), or, when it is not
 * known how the pack keeps its colours, over the finished picture where nothing stands.
 */
public final class SkyStage {
    private static final Stage[] WINDOW = {Stage.AFTER_SKY, Stage.AFTER_ENTITIES, Stage.AFTER_TRANSLUCENT_BLOCKS};

    /** Only while {@link #window} draws, on the thread that draws. */
    private static boolean apart;

    private SkyStage() {}

    public static boolean packed() {
        return ShaderPacks.on();
    }

    /** Whether what is drawn right now goes through a shader pack: a window in the place of the world does not. */
    public static boolean throughPack() {
        return !apart && packed();
    }

    /** Whether windows in the place of the world are drawn now. */
    public static boolean now(RenderLevelStageEvent e) {
        return e.getStage() == (packed() ? Stage.AFTER_LEVEL : Stage.AFTER_SKY);
    }

    /** Lets the skies be painted and lays the air of a scene over the world, when it is time for it. */
    public static void stage(RenderLevelStageEvent e) {
        if (e.getStage() == Stage.AFTER_SKY) OwnPaint.begin();
        if (e.getStage() == Stage.AFTER_LEVEL) {
            OwnPaint.end();
            PackSky.done();
        }
        if (PackSky.on()) return; // the pack calls
        if (now(e)) NeoForge.EVENT_BUS.post(new SkyEvent.Paint(e));
        if (e.getStage() != Stage.AFTER_LEVEL) return;
        haze(e, packed(), !packed());
        NeoForge.EVENT_BUS.post(new SkyEvent.Done(e));
    }

    /** Everything solid stands: what one sees through and what flies in the air is drawn over the haze. */
    public static void solid(RenderLevelStageEvent e) {
        if (e.getStage() == Stage.AFTER_BLOCK_ENTITIES && !packed()) haze(e, false, false);
    }

    private static void haze(RenderLevelStageEvent e, boolean pack, boolean before) {
        Matrix4f seen = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        SkyHaze.draw(seen, () -> main.bindWrite(false), pack, before);
    }

    /** Before a sky: what stands in the world stays. */
    public static void open() {
        PackSky.open();
        RenderSystem.depthMask(false);
        if (!packed()) {
            RenderSystem.disableDepthTest();
            return;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        GL11.glDepthRange(1, 1); // as far as it goes
    }

    public static void close() {
        GL11.glDepthRange(0, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    /** What takes the place of the whole world is drawn after the pack is done with it, and looks as it always does. */
    public static void window(RenderLevelStageEvent e, Consumer<RenderLevelStageEvent> to) {
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Lighting.setupLevel();
        // packs leave it so that nothing says how far it is: what lies behind would be painted over what stands before it
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        apart = true;
        try {
            stages(e, to, buffers);
        } finally {
            apart = false;
        }
    }

    private static void stages(
            RenderLevelStageEvent e, Consumer<RenderLevelStageEvent> to, MultiBufferSource.BufferSource buffers) {
        for (Stage s : WINDOW) {
            boolean turned = s != Stage.AFTER_SKY; // the game turns its picture only after the sky
            if (turned) {
                RenderSystem.getModelViewStack().pushMatrix().set(e.getModelViewMatrix());
                RenderSystem.applyModelViewMatrix();
            }
            to.accept(new RenderLevelStageEvent(
                    s,
                    e.getLevelRenderer(),
                    new PoseStack(),
                    e.getModelViewMatrix(),
                    e.getProjectionMatrix(),
                    e.getRenderTick(),
                    e.getPartialTick(),
                    e.getCamera(),
                    e.getFrustum()));
            buffers.endBatch();
            if (!turned) continue;
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
