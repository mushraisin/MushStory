package dev.mce.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Where a place in the world is on the screen, for signs that always keep their size. */
public final class Projection {
    /** From the middle of the screen in GUI units; {@code behind} places are mirrored. */
    public record Spot(float x, float y, boolean behind) {}

    private final Matrix4f view = new Matrix4f();
    private Vec3 eye = Vec3.ZERO;
    /** Another picture is taken meanwhile: signs stay where they are. */
    public boolean holds;

    public void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || holds) return;
        view.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        eye = e.getCamera().getPosition();
    }

    public Spot of(GuiGraphics g, Vec3 place) {
        return of(g.guiWidth(), g.guiHeight(), place);
    }

    public Vec3 eye() {
        return eye;
    }

    /** Which way a point of the screen looks; 0..1 from the left and from the top. */
    public Vec3 ray(double x, double y) {
        Vector4f v =
                new Matrix4f(view).invert().transform(new Vector4f((float) (x * 2 - 1), (float) (1 - y * 2), 1, 1));
        return new Vec3(v.x / v.w, v.y / v.w, v.z / v.w).normalize();
    }

    public Spot of(int width, int height, Vec3 place) {
        Vector4f at = new Vector4f((float) (place.x - eye.x), (float) (place.y - eye.y), (float) (place.z - eye.z), 1);
        view.transform(at);
        float w = Math.max(0.01f, Math.abs(at.w));
        return new Spot(at.x / w * width / 2f, -at.y / w * height / 2f, at.w < 0);
    }

    /** The nearest place that falls right on a dot of the screen, so moving signs stay sharp. */
    public static float snap(float v) {
        float s = (float) Minecraft.getInstance().getWindow().getGuiScale();
        return Math.round(v * s) / s;
    }

    /** 0 in view, 1 out of it, in between near the edge. */
    public static float outside(GuiGraphics g, Spot s) {
        if (s.behind()) return 1;
        float far = Math.max(Math.abs(s.x()) / (g.guiWidth() / 2f), Math.abs(s.y()) / (g.guiHeight() / 2f));
        return Mth.clamp((far - 0.84f) * 10, 0, 1);
    }
}
