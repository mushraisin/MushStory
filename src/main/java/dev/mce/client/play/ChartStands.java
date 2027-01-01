package dev.mce.client.play;

import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** What stands on the land of a map: places, other players and the way to a place (D106). */
final class ChartStands {
    private final ChartScreen screen;

    ChartStands(ChartScreen screen) {
        this.screen = screen;
    }

    List<ChartStage.Piece> pieces(float partial) {
        List<ChartStage.Piece> out = new ArrayList<>();
        for (ChartView.Place p : screen.chart.places) {
            if (!screen.chart.land.has(p.at())) continue;
            Vec3 at = screen.spot(p);
            float far = (float) Math.min(240, at.distanceTo(screen.here()));
            float come = Mth.clamp((screen.stage.rise - far - 14) / 20, 0, 1);
            if (come <= 0) continue;
            boolean on = p == screen.over || p == screen.picked;
            float up = on ? (float) Math.abs(Math.sin(HeroFigure.ticks() / 7)) * 0.7f * screen.stage.scale() : 0;
            float size = 5.6f * (on ? 1.18f : 1) * Ui.settle(come);
            out.add(new ChartStage.Piece(at, ChartStage.item(p.icon()), size, up, 20 - screen.stage.turn));
        }
        for (ChartView.Other o : screen.chart.others)
            if (screen.chart.land.has(o.at()))
                out.add(new ChartStage.Piece(
                        screen.chart.land.spot(o.at().x, o.at().z), ChartCard.head(o), 5, 0, 180 - screen.stage.turn));
        return out;
    }

    /** The way over the land to the place the player looks at. */
    List<Vec3> dashes(Vec3 me, float partial) {
        ChartView.Place p = screen.goal() != null ? screen.goal() : screen.over != null ? screen.over : screen.picked;
        List<Vec3> out = new ArrayList<>();
        if (p == null || !p.travel() || !screen.inWorld()) return out;
        Vec3 end = screen.spot(p);
        double all = me.subtract(end).horizontalDistance(), step = 2.1 * screen.stage.scale();
        double from = screen.goal() == null ? 0 : screen.way(partial) * all, run = HeroFigure.ticks() / 14 % 1 * step;
        for (double d = 3 * screen.stage.scale() + run; d < all - 2.5 * screen.stage.scale(); d += step) {
            if (d < from) continue;
            Vec3 at = me.lerp(end, d / all);
            out.add(screen.stage.ground(at.x, at.z).add(0, 0.5 * screen.stage.scale(), 0));
        }
        return out;
    }
}
