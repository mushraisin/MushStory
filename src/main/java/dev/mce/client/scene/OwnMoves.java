package dev.mce.client.scene;

import dev.mce.client.CameraPlacedEvent;
import dev.mce.runtime.net.KitPayloads;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The player goes in another way than usual (D69). The picture flies without a cut from where the last scene has left
 * it to behind the shoulder, and at the end back to the view the player had; the player leads the body all the time. Who
 * only has to come somewhere keeps the own view from beginning to end.
 */
public final class OwnMoves {
    /** Behind the player, to the right and up from the eyes. */
    private static final double BACK = 3.1, RIGHT = 0.6, UP = 0.15;
    /** The same of the game itself. */
    private static final double USUAL = 4;

    private record Look(Vec3 pos, float yaw, float pitch, double fov) {}

    /** A scene or a talk has the camera. */
    private final BooleanSupplier film;

    private final Consumer<String> say;
    private KitPayloads.Move move;
    private CameraType saved;
    private Look last, from;
    private double fov = 70, room = 1;
    private int blend, age;
    /** It has not begun: a scene is still on. */
    private boolean waits;

    /** @param say shows a line of the story */
    public OwnMoves(BooleanSupplier film, Consumer<String> say) {
        this.film = film;
        this.say = say;
    }

    public void on(KitPayloads.Move m) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.getId() != m.entity()) return;
        KitPayloads.Move was = move;
        move = m.on() ? m : null;
        if (!m.on() && was == null) return;
        // only the place has become known
        if (m.on() && was != null && placeless(m).equals(placeless(was))) return;
        blend = m.blend();
        waits = true;
    }

    /** The camera is not the business of what goes on now. */
    private boolean plain() {
        return move == null || move.plain();
    }

    private static KitPayloads.Move placeless(KitPayloads.Move m) {
        return new KitPayloads.Move(
                m.entity(),
                m.on(),
                m.gait(),
                m.idle(),
                m.third(),
                m.plain(),
                m.blend(),
                m.run(),
                m.jump(),
                Optional.empty(),
                m.text());
    }

    public void reset() {
        if (saved != null) Minecraft.getInstance().options.setCameraType(saved);
        saved = null;
        move = null;
        last = from = null;
        waits = false;
    }

    /** Where the player has to come. */
    public Optional<Vec3> goal() {
        return move == null || film.getAsBoolean() ? Optional.empty() : move.to();
    }

    /** The picture is not where the game has it. */
    private boolean leads() {
        return saved != null && !film.getAsBoolean();
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        if (film.getAsBoolean()) { // what comes after it begins from its last picture
            waits |= move != null;
            return;
        }
        if (waits) begin(mc);
        if (move != null && !move.run()) mc.player.setSprinting(false);
        if (saved == null) return;
        age++;
        if (age >= blend && (plain() || !move.third())) { // in the eyes, or as they had it
            mc.options.setCameraType(plain() ? saved : CameraType.FIRST_PERSON);
            saved = null;
        } else if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK)
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private void begin(Minecraft mc) {
        waits = false;
        if (move != null) move.text().ifPresent(say);
        if (saved == null && plain()) return; // they see as they like, nothing flies
        from = last;
        age = 0;
        room = 1;
        if (saved == null) saved = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private float weight(float partial) {
        float t = blend <= 0 || from == null ? 1 : Mth.clamp((age + partial) / blend, 0, 1);
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    public void onPlaced(CameraPlacedEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null
                || saved == null && !waits
                || film.getAsBoolean()
                || e.camera().getEntity() != p) return;
        if (waits) begin(mc); // the first frame after a scene comes before the next tick
        if (saved == null) return;
        Vec3 eye = p.getEyePosition(e.partial());
        float yaw = p.getViewYRot(e.partial()), pitch = p.getViewXRot(e.partial());
        Vec3 pos = eye;
        if (!plain() && move.third()) pos = behind(mc, eye, yaw, pitch, BACK, RIGHT, UP);
        else if (plain() && saved == CameraType.THIRD_PERSON_BACK) pos = behind(mc, eye, yaw, pitch, USUAL, 0, 0);
        float w = weight(e.partial());
        if (w < 1) {
            around(e, eye, pos, yaw, pitch, w);
            return;
        }
        e.put(pos, yaw, pitch);
    }

    /** From the last picture to the new one in a bow around the player, who stays in sight on the way. */
    private void around(CameraPlacedEvent e, Vec3 eye, Vec3 to, float yaw, float pitch, float w) {
        Vec3 a = from.pos.subtract(eye), b = to.subtract(eye);
        double farA = a.horizontalDistance(), farB = b.horizontalDistance();
        // the side the player is on, seen from both ends; from within the head there is none
        float inA = farA > 0.05 ? toward(a) : farB > 0.05 ? toward(b) : yaw, inB = farB > 0.05 ? toward(b) : inA;
        float in = Mth.rotLerp(w, inA, inB);
        double far = Mth.lerp(w, farA, farB);
        Vec3 pos = eye.add(Vec3.directionFromRotation(0, in).scale(-far)).add(0, Mth.lerp(w, a.y, b.y), 0);
        float off = Mth.rotLerp(w, Mth.wrapDegrees(from.yaw - inA), Mth.wrapDegrees(yaw - inB));
        e.put(pos, in + off, Mth.lerp(w, from.pitch, pitch));
    }

    /** The turn that looks from a place beside the player at the player. */
    private static float toward(Vec3 place) {
        return (float) Math.toDegrees(Mth.atan2(place.x, -place.z));
    }

    /** A wall brings the camera nearer at once, and it goes back slowly. */
    private Vec3 behind(Minecraft mc, Vec3 eye, float yaw, float pitch, double back, double right, double up) {
        Vec3 ahead = Vec3.directionFromRotation(pitch, yaw), side = Vec3.directionFromRotation(0, yaw + 90);
        Vec3 way = ahead.scale(-back).add(side.scale(right)).add(0, up, 0);
        double far = way.length();
        HitResult hit = mc.level.clip(new ClipContext(
                eye,
                eye.add(way.scale((far + 0.3) / far)),
                ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,
                mc.player));
        double free = hit.getType() == HitResult.Type.MISS
                ? 1
                : Mth.clamp((hit.getLocation().distanceTo(eye) - 0.3) / far, 0.1, 1);
        room = free < room ? free : room + (free - room) * 0.06;
        return eye.add(way.scale(room));
    }

    public void onFov(ViewportEvent.ComputeFov e) {
        if (leads() && from != null) e.setFOV(Mth.lerp(weight((float) e.getPartialTick()), from.fov, e.getFOV()));
        fov = e.getFOV();
    }

    /** What the player has seen last, from a scene too. */
    public void onFrame(RenderFrameEvent.Post e) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (camera.isInitialized()) last = new Look(camera.getPosition(), camera.getYRot(), camera.getXRot(), fov);
    }

    /** Slow legs do not make the picture narrow. */
    public void onSpeed(ComputeFovModifierEvent e) {
        if (move != null) e.setNewFovModifier(1);
    }

    public void onInput(MovementInputUpdateEvent e) {
        if (move == null) return;
        if (!move.jump()) e.getInput().jumping = false;
        if (!move.run()) Minecraft.getInstance().options.keySprint.setDown(false);
    }

    public void onRenderHand(RenderHandEvent e) {
        if (leads()) e.setCanceled(true);
    }

    /** From within the head only the inside of it would be seen. */
    public void onRenderPlayer(RenderPlayerEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (!leads() || e.getEntity() != mc.player) return;
        Vec3 at = mc.gameRenderer.getMainCamera().getPosition();
        if (at.distanceToSqr(mc.player.getEyePosition(e.getPartialTick())) < 0.6 * 0.6) e.setCanceled(true);
    }
}
