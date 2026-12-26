package dev.mce.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.anim.FaceMap.Tile;
import dev.mce.client.anim.FacePixels.Dot;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.runtime.anim.FacePlace;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws on one face (D57, D58): coordinates are pixels of the 8x8 face, whatever the skin is drawn in. A
 * higher layer is nearer to the eye.
 *
 * @param place where all of it goes
 */
record FacePen(
        PoseStack.Pose pose,
        MultiBufferSource buffers,
        RenderType skin,
        int light,
        int overlay,
        boolean outer,
        FacePlace place) {
    private static final float FRONT = -4.03f, STEP = 0.012f;
    private static final RenderType WHITE =
            RenderType.entityCutoutNoCull(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));

    FacePen at(FacePlace place) {
        return new FacePen(pose, buffers, skin, light, overlay, outer, place);
    }

    /** A part of the skin and where it is drawn. */
    record Move(Box from, Box to) {
        /** Without what sticks out of {@code in}. */
        Move cut(Box in) {
            float x0 = Math.max(to.x(), in.x()), x1 = Math.min(to.right(), in.right());
            float y0 = Math.max(to.y(), in.y()), y1 = Math.min(to.bottom(), in.bottom());
            float w = from.width() / Math.max(1e-4f, to.width()), h = from.height() / Math.max(1e-4f, to.height());
            return new Move(
                    new Box(from.x() + (x0 - to.x()) * w, from.y() + (y0 - to.y()) * h, (x1 - x0) * w, (y1 - y0) * h),
                    new Box(x0, y0, x1 - x0, y1 - y0));
        }

        /** Where a smaller piece of the part goes. */
        private Box piece(Box b) {
            float w = to.width() / from.width(), h = to.height() / from.height();
            float x0 = Math.max(b.x(), from.x()), x1 = Math.min(b.right(), from.right());
            float y0 = Math.max(b.y(), from.y()), y1 = Math.min(b.bottom(), from.bottom());
            return new Box(to.x() + (x0 - from.x()) * w, to.y() + (y0 - from.y()) * h, (x1 - x0) * w, (y1 - y0) * h);
        }
    }

    /** A box in the colour of one pixel of the skin. */
    void flat(Box b, float tilt, int layer, Dot dot, int tint) {
        float u = dot.u() / 64, v = dot.v() / 64;
        quad(skin, b, -tilt, tilt, layer, u, v, u, v, tint);
    }

    void flat(Box b, int layer, Dot dot) {
        flat(b, 0, layer, dot, 0xFFFFFF);
    }

    /** A box in any colour. */
    void plain(Box b, int layer, int rgb) {
        quad(WHITE, b, 0, 0, layer, 0.5f, 0.5f, 0.5f, 0.5f, rgb);
    }

    /** A part of the face as it is painted, or in the colours given for it; its ends moved up or down. */
    void part(Move m, List<Tile> paint, float tilt, int layer) {
        if (m.to.width() < 0.01f || m.to.height() < 0.01f) return;
        for (Tile t : paint) {
            Box b = m.piece(t.box());
            quad(
                    WHITE,
                    b,
                    tilt * lean(m.to, b.x()),
                    tilt * lean(m.to, b.right()),
                    layer,
                    0.5f,
                    0.5f,
                    0.5f,
                    0.5f,
                    t.color());
        }
        if (!paint.isEmpty()) return;
        float left = outer ? 40 : 8, in = 0.004f; // never touches the next pixel of the skin
        Box f = m.from;
        quad(
                skin,
                m.to,
                -tilt,
                tilt,
                layer,
                (left + f.x() + in) / 64,
                (8 + f.y() + in) / 64,
                (left + f.right() - in) / 64,
                (8 + f.bottom() - in) / 64,
                0xFFFFFF);
    }

    /** -1 at the left end of a part, 1 at the right one. */
    private static float lean(Box all, float x) {
        return 2 * (x - all.x()) / all.width() - 1;
    }

    /** {@code left, right}: how far down the ends go. */
    private void quad(
            RenderType type,
            Box b,
            float left,
            float right,
            int layer,
            float u0,
            float v0,
            float u1,
            float v1,
            int rgb) {
        if (b.width() < 0.01f || b.height() < 0.01f) return;
        float z = (outer ? FRONT - 0.5f : FRONT) - layer * STEP;
        // asked for every time: another kind of drawing in between ends the last one
        VertexConsumer out = buffers.getBuffer(type);
        point(out, b.x(), b.y() + left, z, u0, v0, rgb);
        point(out, b.x(), b.bottom() + left, z, u0, v1, rgb);
        point(out, b.right(), b.bottom() + right, z, u1, v1, rgb);
        point(out, b.right(), b.y() + right, z, u1, v0, rgb);
    }

    private void point(VertexConsumer out, float x, float y, float z, float u, float v, int rgb) {
        float grow = outer ? 1.125f : 1; // the outer layer is half a pixel bigger on every side
        float[] p = place.to(x, y);
        if (!place.same()) for (int i = 0; i < 2; i++) p[i] = Math.max(0, Math.min(8, p[i])); // stays on the face
        out.addVertex(pose, (p[0] - 4) * grow / 16, ((p[1] - 4) * grow - 4) / 16, z / 16)
                .setColor(0xFF000000 | rgb)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, 0, 0, -1);
    }
}
