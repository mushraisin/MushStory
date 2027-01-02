package dev.mce.client.anim;

import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.runtime.anim.BodyPose;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * What a feeling leaves on a face (D264): wet eyes and tears, a blush, a shadow, rings under the eyes, sweat and
 * blood. All of it is small blocks in colours mixed from the skin below, as the mouth is.
 */
final class FaceSigns {
    private static final int WATER = 0xBFE4FF, SHINE = 0xF4FCFF, BLUSH = 0xE2485A, RED = 0xC8404A, SHADE = 0x1E2450, RING = 0x4A3460, BLOOD = 0x8E1018;
    private static final float PALE = 0.65f, HALF = 0.5f, THIN = 0.25f;
    private static final int TINT = 1, TRACK = 9, DROP = 10;

    private final FacePen inner, outer;
    private final FaceMap map;
    private final FacePixels skin;
    private final BodyPose body;
    private final float time, blink;

    private FaceSigns(FacePen inner, FacePen outer, FaceMap map, FacePixels skin, BodyPose body, float time, float blink) {
        this.inner = inner;
        this.outer = outer;
        this.map = map;
        this.skin = skin;
        this.body = body;
        this.time = time;
        this.blink = blink;
    }

    /** Whether there is anything of it on this face now. */
    static boolean any(BodyPose body) {
        return on(body.face(Face.TEARS)) || on(body.face(Face.SKIN)) || on(body.face(Face.DROPS));
    }

    private static boolean on(Vector3f v) {
        return Math.abs(v.x) > 0.02f || v.y > 0.02f || v.z > 0.02f;
    }

    /**
     * @param outer null without the outer layer
     * @param time in ticks, for what runs down
     * @param blink how far the eyes are closed by themselves
     */
    static void draw(FacePen inner, FacePen outer, FaceMap map, ResourceLocation skin, FaceLook own, BodyPose body, float time, float blink) {
        Optional<FacePixels> pixels = FaceMap.pixels(skin);
        if (pixels.isEmpty() || map.eyes().isEmpty()) return;
        FaceSigns s = new FaceSigns(inner, outer, map, pixels.get(), body, time, blink);
        Vector3f tears = own.eyes() ? body.face(Face.TEARS) : new Vector3f(), drops = body.face(Face.DROPS);
        s.tint(clamp(tears.x), body.face(Face.SKIN));
        for (FaceMap.Eye e : map.eyes()) {
            float runs = clamp(e.box().onLeft() ? tears.y : tears.z);
            if (tears.x > 0.02f) s.wet(e, clamp(tears.x));
            if (runs > 0.02f) s.tears(e, runs);
        }
        if (drops.x > 0.02f) s.sweat(clamp(drops.x));
        if (drops.y > 0.02f) s.nose(clamp(drops.y));
        if (drops.z > 0.02f && own.mouth()) s.lips(clamp(drops.z));
    }

    private static float clamp(float v) {
        return Mth.clamp(v, 0, 1);
    }

    private FacePen pen(boolean over) {
        return over ? outer : inner;
    }

    // --- the skin itself ---

    /** Every pixel gets all its tints at once, so nothing lies over another thing. */
    private void tint(float wet, Vector3f v) {
        float blush = clamp(v.x), pale = clamp(-v.x), shade = clamp(v.y), rings = clamp(v.z), rim = wet * 0.3f;
        if (blush + pale + shade + rings + rim < 0.02f) return;
        int n = skin.fine(), like = map.eyes().get(0).skin().color();
        float one = 1f / n, low = eyes();
        Vector3f brows = body.face(Face.BROWS);
        boolean lifted = Math.abs(brows.x) + Math.abs(brows.y) + Math.abs(brows.z) > 0.005f;
        for (int py = 0; py < skin.size(); py++) {
            float y = (py + HALF) * one;
            if (y > low + 2 && pale == 0) break;
            for (int px = 0; px < skin.size(); px++) {
                float x = (px + HALF) * one;
                if (map.eyes().stream().anyMatch(e -> e.box().has(x, y))) continue;
                if (map.mouth().filter(m -> m.box().has(x, y)).isPresent()) continue;
                boolean over = skin.covered(px, py);
                if (over && outer == null) continue;
                int pixel = skin.at(px, py);
                Optional<FaceMap.Brow> brow = map.brows().stream().filter(b -> b.drawn() && b.box().has(x, y)).findFirst();
                if (brow.isPresent()) {
                    if (!lifted) continue;
                    pixel = brow.get().skin().color();
                }
                int c = rgb(pixel), was = c;
                if (FacePixels.apart(pixel, like) < 110) {
                    c = mix(c, faint(c), pale * (x < 1 || x > 7 ? 0.4f : PALE)); // the sides of the head stay as they are
                    if (y < low) c = mix(c, SHADE, shade * (0.5f - 0.24f * y / low));
                    float under = under(x, y);
                    if (under >= 0 && under < 2) {
                        if (under < 1) c = mix(c, RING, rings * 0.42f);
                        if (under < 1) c = mix(c, RED, rim);
                        c = mix(c, BLUSH, blush * (under < 1 ? 0.44f : 0.2f));
                    } else if (blush > 0.6f && y > low && y < low + 1) c = mix(c, BLUSH, (blush - 0.6f) * 0.8f); // over the nose
                }
                if (c != was) pen(over).plain(new Box(px * one, py * one, one, one), TINT, c);
            }
        }
    }

    /** The same skin without blood in it: a little lighter and nearly grey, but never another person's. */
    private static int faint(int c) {
        int grey = Math.min(235, ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 5 + (c & 255) * 2) / 10 + 26);
        return mix(c, grey << 16 | Math.min(255, grey + 3) << 8 | Math.min(255, grey + 4), 0.75f);
    }

    /** A colour of the skin near the mouth as paleness leaves it. */
    static int tone(int c, BodyPose body) {
        return mix(c, faint(c), clamp(-body.face(Face.SKIN).x) * PALE);
    }

    /** How far below an eye a point of the cheeks is; below zero for any other place. */
    private float under(float x, float y) {
        for (FaceMap.Eye e : map.eyes()) {
            Box b = e.box();
            if (x > b.x() && x < b.right() && y > b.bottom()) return y - b.bottom();
        }
        return -1;
    }

    /** Where the eyes end. */
    private float eyes() {
        float low = 0;
        for (FaceMap.Eye e : map.eyes()) low = Math.max(low, e.box().bottom());
        return low;
    }

    // --- water ---

    /** Water stands on the lower lid and a light moves in it. */
    private void wet(FaceMap.Eye e, float much) {
        FacePen pen = at(e);
        if (pen == null) return;
        Box b = e.box();
        float shut = Math.max(blink, clamp(b.onLeft() ? body.face(Face.LIDS).x : body.face(Face.LIDS).y));
        float lid = b.y() + b.height() * Math.min(1, shut), high = 0.1f + 0.14f * much;
        float top = Math.max(lid, b.bottom() - Math.min(high, b.height() * THIN));
        if (b.bottom() - top > 0.02f) pen.plain(new Box(b.x(), top, b.width(), b.bottom() - top), TRACK, WATER);
        else pen.plain(new Box(b.x(), b.bottom() - 0.12f, b.width(), 0.18f), TRACK, mix(rgb(e.skin().color()), WATER, 0.7f));
        if (shut > HALF) return;
        float tremble = THIN * Math.round(Mth.sin(time * 0.35f) * 0.8f);
        float x = b.x() + b.width() / 2 - THIN + tremble * HALF;
        pen.plain(new Box(Mth.clamp(x, b.x(), b.right() - THIN), Math.max(lid, b.y()) + 0.06f, THIN, THIN), DROP, SHINE);
        if (much > HALF) pen.plain(new Box(b.right() - 2 * THIN, top, THIN, THIN), DROP, SHINE);
    }

    private FacePen at(FaceMap.Eye e) {
        return e.outer() ? outer : inner;
    }

    /** First one drop now and then, then a wet track under it, then two of them from every eye. */
    private void tears(FaceMap.Eye e, float much) {
        FacePen pen = at(e);
        if (pen == null) return;
        Box b = e.box();
        boolean left = b.onLeft();
        float outside = left ? b.x() + THIN : b.right() - THIN - HALF, inside = left ? b.right() - HALF : b.x();
        run(pen, outside, b.bottom(), much, left ? 0 : 0.45f);
        if (much > 0.66f && Math.abs(inside - outside) >= HALF) run(pen, inside, b.bottom(), much - 0.3f, left ? 0.6f : 0.15f);
    }

    private void run(FacePen pen, float x, float from, float much, float late) {
        float wet = clamp((much - 0.15f) / 0.35f) * (8 - from);
        for (float y = from; y < from + wet - 0.01f; y += HALF)
            pen.plain(new Box(x, y, HALF, Math.min(HALF, from + wet - y)), TRACK, mix(below(x, y), WATER, 0.34f));
        float every = Mth.lerp(much, 84, 30), t = Mth.frac(time / every + late);
        float fall = Mth.clamp((t - 0.25f) / 0.6f, 0, 1), y = from + fall * fall * (8.6f - from);
        if (t > 0.85f) return;
        float tall = Math.min(0.75f, t * 5);
        pen.plain(new Box(x, y, HALF, tall), DROP, mix(below(x, y), WATER, 0.85f));
        if (tall > THIN) pen.plain(new Box(x, y + tall - THIN, THIN, THIN), DROP + 1, SHINE);
    }

    /** The colour of the skin there. */
    private int below(float x, float y) {
        int last = skin.size() - 1;
        return rgb(skin.at(Mth.clamp((int) ((x + 0.1f) * skin.fine()), 0, last), Mth.clamp((int) ((y + 0.1f) * skin.fine()), 0, last)));
    }

    /** Drops on the temples, one after another. */
    private void sweat(float much) {
        float low = eyes();
        float[][] spots = {{0.25f, low - 2, 0}, {7.25f, low - 1.5f, 0.5f}, {7.25f, low + 1, 0.2f}, {0.25f, low + 0.5f, 0.7f}};
        int n = 1 + Math.round(much * 3);
        for (int i = 0; i < Math.min(n, spots.length); i++) {
            float[] s = spots[i];
            float t = Mth.frac(time / Mth.lerp(much, 110, 56) + s[2]);
            if (t > 0.9f) continue;
            float y = Math.max(0, s[1]) + 2.5f * t * t, tall = Math.min(0.75f, t * 6);
            int px = Math.round(s[0] * skin.fine()), py = Mth.clamp((int) (y * skin.fine()), 0, skin.size() - 1);
            FacePen pen = pen(outer != null && skin.covered(Math.min(px, skin.size() - 1), py));
            pen.plain(new Box(s[0], y, HALF, tall), DROP, mix(below(s[0], y), WATER, 0.8f));
            if (tall > THIN) pen.plain(new Box(s[0], y + tall - THIN, THIN, THIN), DROP + 1, SHINE);
        }
    }

    // --- blood ---

    private void nose(float much) {
        float mouth = map.mouth().map(m -> m.box().y()).orElse(6.5f), from = Math.max(eyes() + HALF, mouth - 1);
        blood(4, from, much * (8 - from));
    }

    private void lips(float much) {
        map.mouth().ifPresent(m -> blood(m.box().right() - HALF, m.box().bottom() - THIN, much * (8 - m.box().bottom() + THIN)));
    }

    private void blood(float x, float from, float far) {
        for (float y = from; y < from + far - 0.01f; y += HALF)
            inner.plain(new Box(x, y, HALF, Math.min(HALF, from + far - y)), TRACK, mix(below(x, y), BLOOD, 0.86f));
        inner.plain(new Box(x, from + far - THIN, THIN, THIN), DROP, 0xC03038);
    }

    /** A pixel of a skin has red lowest. */
    private static int rgb(int pixel) {
        return (pixel & 255) << 16 | pixel & 0xFF00 | pixel >> 16 & 255;
    }

    private static int mix(int a, int b, float t) {
        return FaceMouth.mix(a, b, clamp(t));
    }
}
