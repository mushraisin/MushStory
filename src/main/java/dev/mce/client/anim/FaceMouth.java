package dev.mce.client.anim;

import dev.mce.client.anim.FacePen.Move;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.FacePlace;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * The mouth of a face (D153): the block painted on the skin with one half of it darker when it opens, the lower
 * lip half a pixel down, and blocks at its ends for a smile or for sadness. Nothing is smaller than half a
 * pixel of the skin, and every colour is mixed from the lips and the skin beside them.
 */
final class FaceMouth {
    private static final float HALF = 0.5f;
    private static final int DARK = 0x2C1012;

    private FaceMouth() {}

    /** @param open 0 closed, 1 a little, 2 open; {@code bow}: 1 a smile, -1 sad */
    record Shape(int open, int bow) {
        static Shape of(Vector3f mouth) {
            return new Shape(
                    mouth.x < 0.2f ? 0 : mouth.x < 0.65f ? 1 : 2, mouth.y > 0.3f ? 1 : mouth.y < -0.3f ? -1 : 0);
        }

        boolean rests() {
            return open == 0 && bow == 0;
        }
    }

    static void draw(FacePen face, FaceMap.Mouth m, BodyPose body) {
        Shape s = Shape.of(body.face(Face.MOUTH));
        Box b = m.box();
        FacePlace place = FacePlace.of(body, Feature.MOUTH, b);
        FacePen pen = face.at(place);
        if (!place.same() && m.drawn()) face.flat(b, 0, m.skin());
        if (!m.paint().isEmpty() || m.drawn() && !place.same())
            pen.part(new Move(b, b), m.paint(), 0, place.same() ? 0 : 8);
        if (s.rests()) return;
        int skin = mix(rgb(m.left().color()), rgb(m.right().color()), 0.5f);
        int lips = !m.paint().isEmpty()
                ? m.paint().get(0).color()
                : m.drawn() ? rgb(m.lips().color()) : mix(skin, DARK, 0.25f);
        int inside = mix(lips, mix(mix(0, lips, 0.45f), DARK, 0.4f), 0.6f), soft = mix(lips, skin, 0.35f);
        float x = b.x(), y = b.y(), w = b.width(), mid = y + b.height() / 2, low = b.bottom();
        boolean room = low + HALF <= 8;
        if (s.open > 0) {
            boolean all = s.open == 2 && room;
            pen.plain(new Box(x, y, w, (all ? low : mid) - y), 8, inside);
            if (all) pen.plain(new Box(x, low, w, HALF), 8, lips);
            else pen.plain(new Box(x, mid, w, low - mid), 8, lips);
        } else if (s.bow < 0) pen.plain(new Box(x, mid, w, low - mid), 8, soft);
        if (s.bow > 0) ends(pen, b, 1, y - HALF, soft);
        else if (s.bow < 0) ends(pen, b, HALF, low - HALF, mix(lips, skin, 0.15f));
    }

    private static void ends(FacePen pen, Box b, float wide, float y, int rgb) {
        pen.plain(new Box(b.x() - wide, y, wide, HALF), 8, rgb);
        pen.plain(new Box(b.right(), y, wide, HALF), 8, rgb);
    }

    /** A pixel of a skin has red lowest. */
    private static int rgb(int pixel) {
        return (pixel & 255) << 16 | pixel & 0xFF00 | pixel >> 16 & 255;
    }

    static int mix(int a, int b, float t) {
        int out = 0;
        for (int i = 0; i <= 16; i += 8) {
            int from = a >> i & 255, to = b >> i & 255;
            out |= Mth.clamp(Math.round(from + (to - from) * t), 0, 255) << i;
        }
        return out;
    }
}
