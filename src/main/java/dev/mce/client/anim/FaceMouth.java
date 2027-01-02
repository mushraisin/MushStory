package dev.mce.client.anim;

import dev.mce.client.anim.FacePen.Move;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.FacePlace;
import java.util.List;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * The mouth of a face (D265): only whole pixels on the grid of the skin, as if somebody painted it again for every
 * shape. Nothing slides and there are no halves, a pixel only gets another colour, mixed from the lips and the skin.
 */
final class FaceMouth {
    private static final int DARK = 0x2C1012;
    private static final int OVER = 8;

    private FaceMouth() {}

    /**
     * @param open 0 closed, 1 a little, 2 open, which is a pixel lower
     * @param bow 1 a smile, -1 sad
     * @param wide as for "ee": the pixels beside it get the colour of the lips
     */
    record Shape(int open, int bow, boolean wide) {
        static Shape of(Vector3f mouth) {
            int open = mouth.x < 0.2f ? 0 : mouth.x < 0.62f ? 1 : 2;
            return new Shape(open, mouth.y > 0.3f ? 1 : mouth.y < -0.3f ? -1 : 0, open == 1 && mouth.z > 0.6f);
        }

        boolean rests() {
            return open == 0 && bow == 0;
        }
    }

    static void draw(FacePen face, FaceMap.Mouth m, List<FaceMap.Eye> eyes, BodyPose body) {
        Shape s = Shape.of(body.face(Face.MOUTH));
        Box b = m.box();
        FacePlace place = FacePlace.of(body, Feature.MOUTH, b);
        FacePen pen = face.at(place);
        if (!place.same() && m.drawn()) face.flat(b, 0, m.skin());
        if (!m.paint().isEmpty() || m.drawn() && !place.same())
            pen.part(new Move(b, b), m.paint(), 0, place.same() ? 0 : OVER);
        if (s.rests()) return;
        int skin = FaceSigns.tone(mix(rgb(m.left().color()), rgb(m.right().color()), 0.5f), body);
        int lips = !m.paint().isEmpty()
                ? m.paint().get(0).color()
                : m.drawn() ? rgb(m.lips().color()) : mix(skin, DARK, 0.25f);
        int soft = mix(lips, skin, 0.5f), dark = mix(lips, DARK, 0.45f);
        float one = m.cell(), left = b.x() - one, low = b.bottom();
        boolean below = low + one <= 8.01f;
        if (s.open > 0) pen.plain(b, OVER, s.open == 1 ? dark : mix(lips, DARK, 0.72f));
        if (s.open == 2 && below) pen.plain(new Box(b.x(), low, b.width(), one), OVER, lips);
        if (s.wide) sides(pen, left, b.right(), b.y(), one, soft);
        if (s.bow > 0) {
            if (s.open == 2) sides(pen, left, b.right(), b.y(), one, dark);
            float y = b.y() - one;
            boolean free = eyes.stream().noneMatch(e -> e.box().bottom() > y + 0.01f);
            sides(pen, left, b.right(), free ? y : b.y(), one, soft);
        }
        if (s.bow < 0) sides(pen, left, b.right(), below ? low : b.y(), one, soft);
    }

    /** A pixel on each side of the mouth. */
    private static void sides(FacePen pen, float left, float right, float y, float one, int rgb) {
        if (left >= 0) pen.plain(new Box(left, y, one, one), OVER, rgb);
        if (right + one <= 8) pen.plain(new Box(right, y, one, one), OVER, rgb);
    }

    /** A pixel of a skin has red lowest. */
    static int rgb(int pixel) {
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
