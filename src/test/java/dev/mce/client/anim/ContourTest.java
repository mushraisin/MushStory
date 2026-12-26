package dev.mce.client.anim;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Figure;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class ContourTest {
    /** A body, its outer layer and armour. */
    private static List<ModelPart.Cube> boxes() {
        List<ModelPart.Cube> out = new ArrayList<>();
        for (float grow : new float[] {0, 0.25f, 1})
            out.add(new ModelPart.Cube(
                    16, 16, -4, 0, -2, 8, 12, 4, grow, grow, grow, false, 64, 64, EnumSet.allOf(Direction.class)));
        return out;
    }

    private static List<Fold.Side> sides(ModelPart.Cube box, Figure f) {
        List<Fold.Side> out = new ArrayList<>();
        Contour.add(out, box, f, 6);
        return out;
    }

    private static String key(float... at) {
        StringBuilder s = new StringBuilder();
        for (float v : at) s.append(Math.round(v * 997)).append(' ');
        return s.toString();
    }

    @Test
    void hasNoHolesBetweenItsSides() {
        for (ModelPart.Cube box : boxes())
            for (Figure f : Figure.values()) {
                Map<String, Integer> edges = new HashMap<>();
                for (Fold.Side s : sides(box, f)) {
                    for (int i = 0; i < 4; i++) {
                        Fold.Point a = s.points()[i], b = s.points()[(i + 1) % 4];
                        String x = key(a.x(), a.y(), a.z()), y = key(b.x(), b.y(), b.z());
                        edges.merge(x.compareTo(y) < 0 ? x + y : y + x, 1, Integer::sum);
                    }
                }
                edges.values().removeIf(n -> n == 2);
                assertTrue(edges.isEmpty(), () -> f.id + " " + edges);
            }
    }

    @Test
    void keepsThePictureOfTheSkinAndGrowsWithTheSize() {
        float last = 0;
        for (Figure f : Figure.values()) {
            float front = 0;
            for (Fold.Side s : sides(boxes().get(0), f))
                for (Fold.Point p : s.points()) {
                    assertTrue(p.u() >= 16 / 64f && p.u() <= 40 / 64f && p.v() >= 16 / 64f && p.v() <= 32 / 64f);
                    front = Math.max(front, -2 - p.z());
                    if (p.y() <= 0 || p.y() >= 12) assertTrue(p.z() >= -2.001f, "the neck and the hips stay");
                }
            assertTrue(f == Figure.USUAL || front > last + 0.4f, f.id + " " + front);
            last = front;
        }
    }
}
