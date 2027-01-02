package dev.mce.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.anim.FacePen.Move;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.data.model.FaceDef.Colors;
import dev.mce.data.model.FaceDef.Marks;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.FacePlace;
import dev.mce.runtime.npc.NpcEntity;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

/**
 * Eyes that look, lids, brows and a mouth over the face of a skin (D24). Everything is drawn with
 * pixels of the skin itself (D57). Characters blink on their own; a face nobody animates is untouched.
 */
public final class FaceLayer<T extends LivingEntity, M extends PlayerModel<T>> extends RenderLayer<T, M> {
    private static final double SEEN = 32 * 32;
    /** A face that is not moved. */
    private static final BodyPose STILL = new BodyPose();

    private final ClientAnims anims;
    private final Function<? super T, FaceLook> looks;

    public FaceLayer(RenderLayerParent<T, M> parent, ClientAnims anims, Function<? super T, FaceLook> looks) {
        super(parent);
        this.anims = anims;
        this.looks = looks;
    }

    public static void forget() {
        FaceMap.forget();
    }

    /** Where this skin has its parts, with the marks an author gave; for the editor. */
    public static Optional<Marks> places(ResourceLocation skin, Marks given) {
        return FaceMap.pixels(skin).map(p -> FaceMap.complete(p, given));
    }

    /** Where this body has the parts of its face; for the editor. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Marks places(LivingEntity who) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(who)
                instanceof LivingEntityRenderer renderer)) return Marks.NONE;
        for (Object layer : renderer.layers) {
            if (layer instanceof FaceLayer face)
                return places(renderer.getTextureLocation(who), ((FaceLook) face.looks.apply(who)).marks())
                        .orElse(Marks.NONE);
        }
        return Marks.NONE;
    }

    /** How many pixels of this skin are in one of a 64x64 skin. */
    public static int fine(ResourceLocation skin) {
        return FaceMap.pixels(skin).map(FacePixels::fine).orElse(1);
    }

    @Override
    public void render(
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            T who,
            float limb,
            float limbAmount,
            float partial,
            float age,
            float headYaw,
            float headPitch) {
        M model = getParentModel();
        if (who.isInvisible() || !model.head.visible) return;
        // a figure in an editor window stands nowhere in the world
        if (!(who instanceof Mannequin)
                && Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(who) > SEEN) return;
        BodyPose body = anims.pose(who, partial);
        boolean alive = who instanceof NpcEntity || who instanceof Mannequin m && m.blinks();
        float blink = alive ? blink(who.getUUID().hashCode(), who.tickCount + partial) : 0;
        FaceLook own = looks.apply(who);
        boolean moves = (blink > 0 || body.hasFace()) && (own.eyes() || own.brows() || own.mouth());
        boolean signs = FaceSigns.any(body) && (own.eyes() || own.brows() || own.mouth());
        if (!moves && !signs && own.colors().equals(Colors.NONE)) return;
        var skin = getTextureLocation(who);
        FaceMap map = FaceMap.of(skin, own.marks(), own.colors());
        pose.pushPose();
        model.head.translateAndRotate(pose);
        int overlay = LivingEntityRenderer.getOverlayCoords(who, 0);
        RenderType type = RenderType.entityCutoutNoCull(skin);
        FacePen inner = new FacePen(pose.last(), buffers, type, light, overlay, false, FacePlace.SAME);
        // what is under a mask that is taken off nobody knows
        FacePen outer = model.hat.visible
                ? new FacePen(pose.last(), buffers, type, light, overlay, true, FacePlace.SAME)
                : null;
        for (FaceMap.Eye e : map.eyes())
            if (!e.outer() || outer != null)
                eye(e.outer() ? outer : inner, e, own.eyes() ? body : STILL, own.eyes() ? blink : 0, own.colors());
        for (FaceMap.Brow b : map.brows())
            if (!b.outer() || outer != null) brow(b.outer() ? outer : inner, b, own.brows() ? body : STILL);
        map.mouth()
                .filter(m -> !m.outer() || outer != null)
                .ifPresent(m -> FaceMouth.draw(m.outer() ? outer : inner, m, map.eyes(), own.mouth() ? body : STILL));
        if (signs) FaceSigns.draw(inner, outer, map, skin, own, body, who.tickCount + partial, own.eyes() ? blink : 0);
        pose.popPose();
    }

    /** Closes the eyes for a moment every few seconds, at its own rhythm for each body. */
    private static float blink(int seed, float time) {
        int round = Mth.floor(time / 70);
        float start = Math.floorMod((seed + round * 31) * 7919, 60);
        float t = time - round * 70 - start;
        return t < 0 || t > 5 ? 0 : Math.min(1, 1.7f * (1 - Math.abs(t - 2.5f) / 2.5f));
    }

    private static void eye(FacePen face, FaceMap.Eye e, BodyPose body, float blink, Colors colors) {
        Box eye = e.box();
        FacePlace place = FacePlace.of(body, eye.onLeft() ? Feature.RIGHT_EYE : Feature.LEFT_EYE, eye);
        FacePen pen = face.at(place);
        if (!place.same()) {
            face.flat(eye, 0, e.skin());
            pen.part(new Move(eye, eye), List.of(), 0, 1);
        }
        if (!e.paint().isEmpty()) pen.part(new Move(eye, eye), e.paint(), 0, place.same() ? 0 : 2);
        e.pupil().ifPresent(p -> pupil(pen, e, p, body, colors));
        Vector3f lids = body.face(Face.LIDS);
        lid(pen, e, Math.max(blink, eye.onLeft() ? lids.x : lids.y));
    }

    /** Moves the pupil over the white as far as the eye has room; without room a part of it hides. */
    private static void pupil(FacePen pen, FaceMap.Eye e, Box p, BodyPose body, Colors colors) {
        Vector3f look = body.face(Face.LOOK), size = body.faceSize(Feature.LOOK);
        boolean same = look.x == 0 && look.y == 0 && Math.abs(size.x - 1) < 1e-3f && Math.abs(size.y - 1) < 1e-3f;
        Box eye = e.box();
        if (same) {
            if (!e.iris().isEmpty())
                pen.part(
                        new Move(p, p),
                        e.iris(),
                        0,
                        pen.place().same() ? 0 : 4); // flat: from the side the old one would show
            return;
        }
        float w = p.width() * Mth.clamp(size.x, 0, FacePlace.BIG), h = p.height() * Mth.clamp(size.y, 0, FacePlace.BIG);
        // the character's right is our left
        float dx = far(-look.x, p.x() - eye.x(), eye.right() - p.right());
        float dy = far(-look.y, p.y() - eye.y(), eye.bottom() - p.bottom());
        float x = p.x() + (p.width() - w) / 2 + dx, y = p.y() + (p.height() - h) / 2 + dy;
        float hide = dy == 0 ? Mth.clamp(-look.y, -1, 1) * 0.45f * h : 0;
        float top = Math.max(0, hide), low = Math.max(0, -hide);
        if (colors.eyes().isPresent()) pen.plain(p, 3, colors.eyes().get());
        else pen.flat(p, 3, e.white());
        float y0 = Math.max(eye.y(), y + top), y1 = Math.min(eye.bottom(), y + h - low);
        Move m = new Move(p, new Box(x, y, w, h)).cut(new Box(eye.x(), y0, eye.width(), y1 - y0));
        pen.part(m, e.iris(), 0, 4);
    }

    private static float far(float way, float before, float after) {
        float w = Mth.clamp(way, -1, 1);
        return w < 0 ? w * before : w * after;
    }

    private static void lid(FacePen pen, FaceMap.Eye e, float closed) {
        if (closed <= 0.02f) return;
        Box b = e.box();
        float shut = Math.min(1, closed), low = b.y() + b.height() * shut, over = shut > 0.9f ? 0.04f : 0;
        pen.flat(
                new Box(b.x() - 0.04f, b.y() - 0.04f, b.width() + 0.08f, low + over - b.y() + 0.04f),
                0,
                5,
                e.skin(),
                0xF2ECEC);
        pen.flat(new Box(b.x(), low - 0.2f * shut, b.width(), 0.2f * shut), 0, 6, e.skin(), 0x8C7C78); // lashes
    }

    /** x, y: how high the right and left brow are; z: angry above zero, sad below. */
    private static void brow(FacePen face, FaceMap.Brow b, BodyPose body) {
        Vector3f v = body.face(Face.BROWS);
        Box at = b.box();
        boolean left = at.onLeft();
        FacePlace place = FacePlace.of(body, left ? Feature.RIGHT_BROW : Feature.LEFT_BROW, at);
        boolean still = place.same() && Math.abs(v.x) + Math.abs(v.y) + Math.abs(v.z) <= 0.005f;
        if (still && b.paint().isEmpty()) return;
        float up = Mth.clamp(left ? v.x : v.y, -1, 1) * 0.6f, tilt = Mth.clamp(v.z, -1, 1) * 0.3f;
        float lean = left ? tilt : -tilt;
        Box to = new Box(at.x(), at.y() - Math.min(up, at.y()), at.width(), at.height());
        FacePen pen = face.at(place);
        if (b.drawn() && !still) face.flat(at, 0, b.skin());
        if (b.own() || !b.paint().isEmpty()) pen.part(new Move(at, to), b.paint(), lean, still ? 0 : 7);
        else pen.flat(to, lean, 7, b.hair(), 0xA0A0A0);
    }
}
