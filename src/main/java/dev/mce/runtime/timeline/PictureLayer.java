package dev.mce.runtime.timeline;

import dev.mce.data.model.Enums;
import java.util.ArrayList;
import java.util.List;

/**
 * One look of the picture and how much of it is seen (D60).
 *
 * @param weight 0 to 1
 * @param color for {@link Enums.Look#TINT}
 */
public record PictureLayer(Enums.Look look, double weight, int color) {
    /** More at once is only mud. */
    public static final int MOST = 4;

    public static final int WHITE = 0xFFFFFF;

    /** The same look twice counts once, by its stronger part; of too many the weakest go. */
    public static List<PictureLayer> together(List<PictureLayer> all) {
        List<PictureLayer> out = new ArrayList<>();
        for (PictureLayer l : all) {
            if (l.weight <= 0) continue;
            int same = -1;
            for (int i = 0; i < out.size(); i++) if (out.get(i).look == l.look && out.get(i).color == l.color) same = i;
            if (same < 0) out.add(l);
            else if (out.get(same).weight < l.weight) out.set(same, l);
        }
        while (out.size() > MOST) {
            int weak = 0;
            for (int i = 1; i < out.size(); i++) if (out.get(i).weight < out.get(weak).weight) weak = i;
            out.remove(weak);
        }
        return out;
    }
}
