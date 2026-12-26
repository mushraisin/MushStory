package dev.mce.editor;

import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Place;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;

/** Shows in the picture where the picked light shines (D76): the light itself cannot be seen. */
final class LampSight {
    private static final int SIDES = 24;
    private static final double SHOWN = 4;

    private LampSight() {}

    /** @param at where it is and which way it is turned; {@code middle} is what it turns around */
    static void render(
            GuiGraphics g,
            Screen s,
            Projection screen,
            AnchorFrame frame,
            Place at,
            V3 middle,
            Lamp lamp,
            boolean picked) {
        int color = Ui.fade(0xFF000000 | lamp.color(), picked ? 0.9f : 0.35f);
        double far = lamp.cone().isPresent() ? Math.min(SHOWN, lamp.range()) : 0;
        double wide = lamp.cone().isPresent()
                ? far * Math.tan(Math.toRadians(Math.min(150, lamp.cone().get()) / 2))
                : 0.45;
        float[] from = spot(s, screen, frame, at.point(middle)), last = null;
        for (int i = 0; i <= SIDES; i++) {
            double a = Math.PI * 2 * i / SIDES;
            V3 rim = new V3(middle.x() + far, middle.y() + Math.cos(a) * wide, middle.z() + Math.sin(a) * wide);
            float[] p = spot(s, screen, frame, at.point(rim));
            if (p != null && last != null) Strokes.line(g, last[0], last[1], p[0], p[1], 1, color);
            if (p != null && from != null && far > 0 && i % (SIDES / 4) == 0)
                Strokes.line(g, from[0], from[1], p[0], p[1], 1, color);
            last = p;
        }
    }

    private static float[] spot(Screen s, Projection screen, AnchorFrame frame, V3 at) {
        V3 w = frame.toWorld(at);
        Projection.Spot p = screen.of(s.width, s.height, new Vec3(w.x(), w.y(), w.z()));
        return p.behind() ? null : new float[] {s.width / 2f + p.x(), s.height / 2f + p.y()};
    }
}
