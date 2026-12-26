package dev.mce.editor;

import dev.mce.client.ui.Strokes;
import dev.mce.data.model.Contact;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Grip;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.timeline.EffectMath;
import dev.mce.runtime.timeline.Place;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** The effect as it is seen in its editor (D61): on the ground, on somebody, in a hand, or on the way. */
final class EffectStage {
    enum Where {
        GROUND,
        BODY,
        HAND,
        MOVING
    }

    private static final double ROUND = 70, FAR = 1.4;

    final FigureView figure = new FigureView();
    private final EffectView view = new EffectView(figure);
    Where where = Where.GROUND;
    /** Whether somebody stands beside, to see how large it is. */
    private final BodyPose still = new BodyPose();

    float[] spot(V3 at) {
        return view.spot(at);
    }

    float unit() {
        return view.unit();
    }

    /** Where the effect is at a moment of its own time. */
    Place at(double time) {
        return switch (where) {
            case GROUND -> Place.HERE;
            case BODY -> new Place(V3.ZERO, Place.HERE.turn());
            case HAND -> Grip.of(new Touches.Body(V3.ZERO, 0, 0, 0, still), Contact.RIGHT_HAND);
            case MOVING -> {
                double a = 2 * Math.PI * time / ROUND;
                V3 pos = new V3(FAR * Math.cos(a), 0.6, FAR * Math.sin(a));
                yield new Place(pos, Place.turn(new V3(0, Math.toDegrees(a) + 90, 0)));
            }
        };
    }

    List<EffectMath.Dot> dots(EffectDef def, double time) {
        List<EffectMath.Dot> out = new ArrayList<>();
        EffectMath.dots(new EffectMath.Run(def, def.ticks(), 7, 1, this::at), time, out);
        return out;
    }

    /** Steps back so far that all of it is seen. */
    void fit(EffectDef def) {
        double low = 0, high = 1.4, wide = 1;
        for (double t = 2; t < Math.min(def.over(def.ticks()), 200); t += 6)
            for (EffectMath.Dot d : dots(def, t)) {
                low = Math.min(low, d.at().y());
                high = Math.max(high, d.at().y() + d.size() / 2);
                wide = Math.max(wide, Math.max(Math.abs(d.at().x()), Math.abs(d.at().z())));
            }
        figure.fit((float) wide * 2, (float) low, (float) high);
    }

    void render(GuiGraphics g, EffectDef def, double time) {
        List<EffectMath.Dot> all = def == null ? List.of() : dots(def, time);
        view.render(g, all, where == Where.BODY || where == Where.HAND, still, () -> {
            if (where == Where.MOVING) way(g);
        });
    }

    private void way(GuiGraphics g) {
        for (int i = 0; i < 36; i++) {
            float[] a = spot(at(ROUND * i / 36).pos()),
                    b = spot(at(ROUND * (i + 1) / 36).pos());
            Strokes.line(g, a[0], a[1], b[0], b[1], 1, 0x30FFFFFF);
        }
        g.flush();
    }
}
