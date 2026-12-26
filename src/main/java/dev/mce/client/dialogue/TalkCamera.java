package dev.mce.client.dialogue;

import dev.mce.data.model.Enums.TalkView;
import dev.mce.data.model.V3;
import dev.mce.runtime.dialogue.TalkShots;
import dev.mce.runtime.net.DialoguePayloads;
import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Shows the talk like a film (D63): from the shoulder, the face, both of them. Scenes have their own camera. */
public final class TalkCamera {
    /** How long the way back into the eyes takes. */
    private static final int BACK = 8;

    /** @param fov negative: as the player has it */
    private record Look(Vec3 pos, float yaw, float pitch, double fov) {}

    private final BooleanSupplier scene;
    private Marker camera;
    private CameraType saved;
    private TalkView view = TalkView.EYES;
    private int with = -1;
    private int side = 1;
    private int blend;
    private long since;
    private Look from, last;
    private float weight = 1;

    public TalkCamera(BooleanSupplier scene) {
        this.scene = scene;
    }

    /** Whether the picture is not from the eyes of the player now. */
    public boolean filming() {
        return saved != null && !scene.getAsBoolean();
    }

    public void show(DialoguePayloads.Shot p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || scene.getAsBoolean()) return;
        if (p.view() == TalkView.EYES && saved == null) return;
        Look now = last != null && saved != null ? last : eyes(mc, 1);
        view = p.view();
        with = p.entity();
        blend = p.blend();
        since = mc.level.getGameTime();
        from = now;
        side = view == TalkView.EYES ? 1 : freeSide(mc);
        if ((view == TalkView.BOTH || view == TalkView.WIDE) && free(mc) < 0.85) { // a narrow room
            view = TalkView.SHOULDER;
            side = freeSide(mc);
        }
        if (saved != null) return;
        if (camera == null || camera.level() != mc.level) camera = new Marker(EntityType.MARKER, mc.level);
        saved = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        place(mc, 0);
        mc.setCameraEntity(camera);
    }

    /** The talk is over. */
    public void leave() {
        if (saved != null) show(new DialoguePayloads.Shot(TalkView.EYES, -1, BACK));
    }

    /** Back into the eyes at once: a scene begins, or the world is gone. */
    public void cut() {
        if (saved == null) return;
        Minecraft mc = Minecraft.getInstance();
        mc.options.setCameraType(saved);
        if (mc.player != null && mc.getCameraEntity() == camera) mc.setCameraEntity(mc.player);
        saved = null;
        last = null;
        camera = null;
        view = TalkView.EYES;
    }

    public void onFrame(RenderFrameEvent.Pre e) {
        if (saved == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || scene.getAsBoolean()) {
            cut();
            return;
        }
        if (mc.getCameraEntity() != camera) mc.setCameraEntity(camera);
        place(mc, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (view == TalkView.EYES && weight >= 1) cut();
    }

    private void place(Minecraft mc, float partial) {
        double age = mc.level.getGameTime() - since + partial;
        float t = blend <= 0 ? 1 : (float) Mth.clamp(age / blend, 0, 1);
        weight = t * t * (3 - 2 * t);
        Look to = view == TalkView.EYES ? eyes(mc, partial) : shot(mc, partial, age / 20);
        last = to;
        if (weight < 1 && from != null)
            last = new Look(
                    from.pos.lerp(to.pos, weight),
                    Mth.rotLerp(weight, from.yaw, to.yaw),
                    Mth.lerp(weight, from.pitch, to.pitch),
                    to.fov);
        camera.setPos(last.pos);
        camera.setYRot(last.yaw);
        camera.setXRot(last.pitch);
        camera.setOldPosAndRot();
    }

    private static Look eyes(Minecraft mc, float partial) {
        return new Look(
                mc.player.getEyePosition(partial), mc.player.getViewYRot(partial), mc.player.getViewXRot(partial), -1);
    }

    private Look shot(Minecraft mc, float partial, double seconds) {
        return look(mc, TalkShots.of(view, v(mc.player.getEyePosition(partial)), v(them(mc, partial)), side, seconds));
    }

    /** The eyes of the one who speaks; without them, a place before the player. */
    private Vec3 them(Minecraft mc, float partial) {
        Entity e = mc.level.getEntity(with);
        if (e != null) return e.getEyePosition(partial);
        return mc.player
                .getEyePosition(partial)
                .add(Vec3.directionFromRotation(0, mc.player.getYRot()).scale(2.5));
    }

    /** A wall in the way brings the camera nearer. */
    private static Look look(Minecraft mc, TalkShots.Shot s) {
        Vec3 at = new Vec3(s.to().x(), s.to().y(), s.to().z());
        Vec3 pos = at.add(way(mc, s).scale(free(mc, s)));
        Vec3 d = at.subtract(pos);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        return new Look(pos, yaw, pitch, s.fov());
    }

    private static Vec3 way(Minecraft mc, TalkShots.Shot s) {
        return new Vec3(
                s.from().x() - s.to().x(), s.from().y() - s.to().y(), s.from().z() - s.to().z());
    }

    /** How much of the way from what is looked at to the camera is free, 0 to 1. */
    private static double free(Minecraft mc, TalkShots.Shot s) {
        Vec3 at = new Vec3(s.to().x(), s.to().y(), s.to().z()), way = way(mc, s);
        double far = way.length();
        // a little further than the camera, so that it does not stand in the wall
        HitResult hit = mc.level.clip(new ClipContext(
                at, at.add(way.scale((far + 0.3) / far)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return 1;
        return Mth.clamp((hit.getLocation().distanceTo(at) - 0.3) / far, 0.15, 1);
    }

    private double free(Minecraft mc) {
        return free(mc, TalkShots.of(view, v(mc.player.getEyePosition()), v(them(mc, 1)), side, 0));
    }

    private int freeSide(Minecraft mc) {
        V3 me = v(mc.player.getEyePosition()), them = v(them(mc, 1));
        double right = free(mc, TalkShots.of(view, me, them, 1, 0));
        return right >= free(mc, TalkShots.of(view, me, them, -1, 0)) ? 1 : -1;
    }

    private static V3 v(Vec3 p) {
        return new V3(p.x, p.y, p.z);
    }

    public void onFov(ViewportEvent.ComputeFov e) {
        if (!filming() || last == null) return;
        double a = from == null || from.fov < 0 ? e.getFOV() : from.fov, b = last.fov < 0 ? e.getFOV() : last.fov;
        e.setFOV(Mth.lerp(weight, a, b));
    }

    public void onRenderHand(RenderHandEvent e) {
        if (filming()) e.setCanceled(true);
    }

    /** From within the head of the player only the inside of it would be seen. */
    public void onRenderPlayer(RenderPlayerEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (filming()
                && e.getEntity() == mc.player
                && last != null
                && last.pos.distanceToSqr(mc.player.getEyePosition()) < 0.7 * 0.7) e.setCanceled(true);
    }
}
