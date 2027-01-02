package dev.mce.client.anim;

import static dev.mce.client.anim.FacePixels.apart;
import static dev.mce.client.anim.FacePixels.bright;

import dev.mce.client.anim.FacePixels.Dot;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.data.model.FaceDef.Colors;
import dev.mce.data.model.FaceDef.Marks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * What of a face can be moved and the colours to cover its old place with (D24, D57). The places come
 * from the author; those that were not marked are found in the picture.
 */
record FaceMap(List<Eye> eyes, List<Brow> brows, Optional<Mouth> mouth) {
    private static final int KEPT = 256;
    private static final Map<ResourceLocation, Optional<FacePixels>> PIXELS = new HashMap<>();
    private static final Map<Key, FaceMap> KNOWN = new HashMap<>();

    private record Key(ResourceLocation skin, Marks marks, Colors colors) {}

    /** A row of pixels of one colour an author chose, 0xRRGGBB. */
    record Tile(Box box, int color) {}

    /**
     * @param pupil what moves when it looks around; without it the eye only blinks
     * @param white the colour left where the pupil was
     * @param paint the eye without its pupil in a colour of the author, or empty
     * @param iris the same for the pupil
     * @param outer painted on the outer layer
     */
    record Eye(Box box, Optional<Box> pupil, Dot white, Dot skin, List<Tile> paint, List<Tile> iris, boolean outer) {}

    /**
     * @param drawn the skin has a brow there that has to be covered when it moves
     * @param own what moves is this brow; otherwise one is drawn in the colour of the hair, the same on both sides
     */
    record Brow(Box box, Dot skin, Dot hair, boolean drawn, boolean own, List<Tile> paint, boolean outer) {}

    /**
     * @param left the pixel beside it, and {@code right}: with a beard they are not the skin
     * @param drawn the skin has a mouth there; otherwise it is seen only when it moves
     * @param cell how large a pixel of it is: as high as it is painted
     */
    record Mouth(
            Box box,
            Dot lips,
            Dot skin,
            Dot left,
            Dot right,
            boolean drawn,
            List<Tile> paint,
            float cell,
            boolean outer) {}

    static FaceMap of(ResourceLocation skin, Marks marks, Colors colors) {
        Key key = new Key(skin, marks, colors);
        FaceMap m = KNOWN.get(key);
        if (m != null) return m;
        if (KNOWN.size() >= KEPT) KNOWN.clear(); // marking a face makes a new one with every move
        m = pixels(skin).map(p -> of(p, marks, colors)).orElse(new FaceMap(List.of(), List.of(), Optional.empty()));
        KNOWN.put(key, m);
        return m;
    }

    static Optional<FacePixels> pixels(ResourceLocation skin) {
        Optional<FacePixels> known = PIXELS.get(skin);
        if (known != null) return known;
        Optional<FacePixels> read = FacePixels.read(skin);
        if (read.isPresent()) PIXELS.put(skin, read); // a picture that is not there yet may still come
        return read;
    }

    /** Resources were loaded again, or another server has other pictures of the same names. */
    static void forget() {
        PIXELS.clear();
        KNOWN.clear();
    }

    static FaceMap of(FacePixels p, Marks marks, Colors colors) {
        Marks all = complete(p, marks);
        List<Box> pupils = all.pupils().orElse(List.of());
        List<Eye> eyes = all.eyes().orElse(List.of()).stream()
                .map(b -> eye(p, b, pupils.stream().filter(b::meets).findFirst().map(x -> inside(x, b)), colors))
                .toList();
        List<Box> over = all.brows().orElse(List.of());
        boolean own = over.stream().allMatch(b -> differs(p, b, p.around(b, true, false)));
        return new FaceMap(
                eyes,
                over.stream().map(b -> brow(p, b, own, colors)).toList(),
                all.mouth().orElse(List.of()).stream().findFirst().map(b -> mouth(p, b, colors)));
    }

    /** A part in another colour; what is darker than its brightest pixel stays so. */
    private static List<Tile> paint(FacePixels p, Box b, Optional<Box> without, Optional<Integer> color) {
        if (color.isEmpty()) return List.of();
        List<int[]> all = p.inside(b).stream()
                .filter(at ->
                        without.isEmpty() || !without.get().has((at[0] + 0.5f) / p.fine(), (at[1] + 0.5f) / p.fine()))
                .toList();
        int most = Math.max(
                1, all.stream().mapToInt(at -> bright(p.at(at[0], at[1]))).max().orElse(1));
        List<Tile> out = new ArrayList<>();
        float one = 1f / p.fine();
        for (int[] at : all) {
            int c = shade(color.get(), Math.max(0.15f, (float) bright(p.at(at[0], at[1])) / most));
            Box here = new Box(at[0] * one, at[1] * one, one, one);
            Tile last = out.isEmpty() ? null : out.get(out.size() - 1);
            boolean on = last != null
                    && last.color == c
                    && last.box.y() == here.y()
                    && Math.abs(last.box.right() - here.x()) < 1e-3f;
            if (on) out.set(out.size() - 1, new Tile(new Box(last.box.x(), here.y(), last.box.width() + one, one), c));
            else out.add(new Tile(here, c));
        }
        return List.copyOf(out);
    }

    private static int shade(int rgb, float by) {
        int out = 0;
        for (int i = 0; i <= 16; i += 8) out |= Math.round((rgb >> i & 255) * by) << i;
        return out;
    }

    /** The places of all parts: the author's, and what was found for the parts nobody marked. */
    static Marks complete(FacePixels p, Marks given) {
        FaceFinder.Found found = FaceFinder.find(p.rough());
        List<Box> eyes = given.eyes().orElse(found.eyes());
        List<Box> pupils = given.pupils()
                .orElseGet(
                        () -> eyes.stream().flatMap(b -> pupil(p, b).stream()).toList());
        return new Marks(
                Optional.of(eyes),
                Optional.of(pupils),
                Optional.of(given.brows().orElse(found.brows())),
                Optional.of(given.mouth().orElse(found.mouth())));
    }

    /** What is dark in an eye with some white in it. */
    static Optional<Box> pupil(FacePixels p, Box eye) {
        int white = 0xFF000000;
        List<int[]> all = p.inside(eye);
        for (int[] at : all) if (bright(p.at(at[0], at[1])) > bright(white)) white = p.at(at[0], at[1]);
        int x0 = Integer.MAX_VALUE, y0 = x0, x1 = -1, y1 = -1;
        for (int[] at : all) {
            if (apart(p.at(at[0], at[1]), white) <= 90) continue;
            x0 = Math.min(x0, at[0]);
            y0 = Math.min(y0, at[1]);
            x1 = Math.max(x1, at[0] + 1);
            y1 = Math.max(y1, at[1] + 1);
        }
        float n = p.fine();
        Box b = x1 < 0 ? eye : new Box(x0 / n, y0 / n, (x1 - x0) / n, (y1 - y0) / n);
        boolean roomless = b.width() >= eye.width() && b.height() >= eye.height();
        return roomless ? Optional.empty() : Optional.of(b);
    }

    private static Box inside(Box b, Box in) {
        float x = Math.max(b.x(), in.x()), y = Math.max(b.y(), in.y());
        return new Box(x, y, Math.min(b.right(), in.right()) - x, Math.min(b.bottom(), in.bottom()) - y);
    }

    private static Eye eye(FacePixels p, Box b, Optional<Box> found, Colors colors) {
        Optional<Box> pupil = found;
        Dot white = null;
        for (int[] at : p.inside(b)) {
            float x = (at[0] + 0.5f) / p.fine(), y = (at[1] + 0.5f) / p.fine();
            if (pupil.isPresent() && pupil.get().has(x, y)) continue;
            Dot d = p.dot(at[0], at[1]);
            if (white == null || bright(d.color()) > bright(white.color())) white = d;
        }
        // above an eye there is often a brow
        Dot skin = p.around(b, false, true);
        if (white == null) pupil = Optional.empty();
        // an eye of one colour is all pupil
        Optional<Integer> whole = pupil.isEmpty() && colors.pupils().isPresent() ? colors.pupils() : colors.eyes();
        return new Eye(
                b,
                pupil,
                white == null ? skin : white,
                skin,
                paint(p, b, pupil, whole),
                pupil.map(x -> paint(p, x, Optional.empty(), colors.pupils())).orElse(List.of()),
                p.covered(b));
    }

    private static Brow brow(FacePixels p, Box b, boolean own, Colors colors) {
        Dot skin = p.around(b, true, false), hair = p.dot(p.size() / 2 - 1, 0);
        List<Tile> paint = own
                ? paint(p, b, Optional.empty(), colors.brows())
                : colors.brows().map(c -> List.of(new Tile(b, c))).orElse(List.of());
        return new Brow(b, skin, hair, differs(p, b, skin), own, paint, p.covered(b));
    }

    private static Mouth mouth(FacePixels p, Box b, Colors colors) {
        Dot skin = p.around(b, true, true);
        int x = (int) ((b.x() + b.width() / 2) * p.fine() - 0.01f), y = (int) ((b.y() + b.height() / 2) * p.fine());
        boolean drawn = differs(p, b, skin);
        List<Tile> paint = drawn
                ? paint(p, b, Optional.empty(), colors.mouth())
                : colors.mouth().map(c -> List.of(new Tile(b, c))).orElse(List.of());
        int row = Math.min(p.size() - 1, y);
        int before = Math.round(b.x() * p.fine()) - 1, after = Math.round(b.right() * p.fine());
        Dot left = before < 0 ? skin : p.dot(before, row), right = after >= p.size() ? skin : p.dot(after, row);
        return new Mouth(b, p.dot(x, row), skin, left, right, drawn, paint, Math.clamp(b.height(), 1f / p.fine(), 1), p.covered(b));
    }

    /** Whether something is painted there at all. */
    private static boolean differs(FacePixels p, Box b, Dot skin) {
        List<int[]> all = p.inside(b);
        long other = all.stream()
                .filter(at -> apart(p.at(at[0], at[1]), skin.color()) > 24)
                .count();
        return other * 2 >= all.size();
    }
}
