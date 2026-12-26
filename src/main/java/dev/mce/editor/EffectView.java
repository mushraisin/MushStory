package dev.mce.editor;

import dev.mce.client.effect.EffectSketch;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.timeline.EffectMath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector3f;

/** Particles around a figure in a window (D61): some are behind it and some before it. */
record EffectView(FigureView figure) implements EffectSketch.View {
    @Override
    public float[] spot(V3 at) {
        return figure.place(at);
    }

    @Override
    public Vector3f seen(Vector3f way) {
        return figure.seen(way);
    }

    @Override
    public float unit() {
        return figure.scale();
    }

    private float depth(V3 at) {
        return figure.seen(new Vector3f((float) at.x(), (float) at.y(), (float) at.z())).z;
    }

    /** @param before is drawn right under the nearest particles */
    void render(GuiGraphics g, List<EffectMath.Dot> all, boolean somebody, BodyPose pose, Runnable before) {
        List<EffectMath.Dot> far = new ArrayList<>(), near = new ArrayList<>();
        for (EffectMath.Dot d : all) (depth(d.at()) < 0 ? far : near).add(d);
        Comparator<EffectMath.Dot> order = Comparator.comparingDouble(d -> depth(d.at()));
        far.sort(order);
        near.sort(order);
        figure.stage(g, () -> EffectSketch.draw(g, this, far), somebody, pose);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300); // the figure has a depth
        figure.inside(g, () -> {
            before.run();
            EffectSketch.draw(g, this, near);
        });
        g.pose().popPose();
    }
}
