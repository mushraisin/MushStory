package dev.mce.client.scene;

import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.play.ChaseFrame;
import dev.mce.client.play.ChaseFront;
import dev.mce.client.ui.Keys;
import dev.mce.data.model.Chase;
import dev.mce.runtime.net.FightPayloads;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * How near it is behind the player (D80, D162): it takes the picture from the edges, the ground shakes, and with a key held
 * the player looks over the shoulder while running on.
 */
public final class ChaseFeel {
    /** So much of the picture is taken when it is right behind; the rest only when the player is caught. */
    private static final float MOST = 0.27f, ALL = 1.02f;

    private static final int HINT = 130;

    private final BooleanSupplier effects;
    private final KeyMapping back;
    private final ChaseFrame frame = new ChaseFrame();
    private final ChaseFront front = new ChaseFront();
    private Chase.Kind kind = Chase.Kind.COLLAPSE;
    private Optional<Vec3> next = Optional.empty();
    private float wanted, near, was;
    private float cover, coverWas, turn, turnWas;
    private int age, since;
    private boolean on, taken;

    public ChaseFeel(BooleanSupplier effects, KeyMapping back) {
        this.effects = effects;
        this.back = back;
    }

    public void on(FightPayloads.Chased c) {
        kind = c.kind();
        wanted = c.on() ? c.near() : 0;
        next = c.taken() ? Optional.empty() : c.next();
        if (c.on() && !on) since = 0;
        on = c.on();
        if (taken && !c.taken()) turn = turnWas = 0; // the picture is still covered: it opens on the way ahead
        taken = c.on() && c.taken();
        front.on(c.on() ? c.front() : null, c.yaw(), c.width());
    }

    /** Where to run. */
    public Optional<Vec3> next() {
        return next;
    }

    public void reset() {
        wanted = near = was = cover = coverWas = turn = turnWas = 0;
        on = taken = false;
        next = Optional.empty();
        frame.reset();
        front.reset();
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        age++;
        since++;
        was = near;
        near += (wanted - near) * 0.15f;
        if (near < 0.003f && wanted == 0) near = 0;
        coverWas = cover;
        float to = effects.getAsBoolean() ? near * MOST : 0;
        cover = taken ? Math.min(ALL, cover + 0.02f + cover * 0.16f) : cover + (to - cover) * 0.2f;
        if (cover < 0.004f && to == 0) cover = 0;
        turnWas = turn;
        boolean looks = on && (taken || mc.screen == null && back.isDown());
        turn = Mth.clamp(turn + (looks ? 0.2f : -0.2f), 0, 1);
        frame.tick(kind, cover);
        front.tick();
    }

    private float turn(double partial) {
        float t = (float) Mth.lerp(partial, turnWas, turn);
        return t * t * (3 - 2 * t);
    }

    /** Over the shoulder; the body runs on where it was going. */
    public void onPlaced(CameraPlacedEvent e) {
        float t = turn(e.partial());
        Minecraft mc = Minecraft.getInstance();
        if (t <= 0 || mc.player == null || e.camera().getEntity() != mc.player || !mc.options.getCameraType().isFirstPerson())
            return;
        Vec3 pos = e.camera().getPosition();
        float yaw = e.camera().getYRot(), way = 172;
        if (taken && front.at() != null) { // it is seen as it comes
            Vec3 to = front.at().subtract(pos);
            way = Mth.wrapDegrees((float) Math.toDegrees(Mth.atan2(-to.x, to.z)) - yaw);
        }
        e.put(pos, yaw + way * t, Mth.lerp(t, e.camera().getXRot(), -4));
    }

    public void onHand(RenderHandEvent e) {
        if (turn(e.getPartialTick()) > 0.15f) e.setCanceled(true);
    }

    public void onStage(RenderLevelStageEvent e) {
        front.draw(e, kind);
    }

    private float near(double partial) {
        return effects.getAsBoolean() ? (float) Mth.lerp(partial, was, near) : 0;
    }

    public void onAngles(ViewportEvent.ComputeCameraAngles e) {
        float n = near(e.getPartialTick());
        if (n <= 0) return;
        double t = age + e.getPartialTick(), p = n * n;
        e.setPitch(e.getPitch() + (float) (p * (0.7 * Math.sin(t * 1.9) + 0.4 * Math.sin(t * 3.3))));
        e.setYaw(e.getYaw() + (float) (p * 0.5 * Math.sin(t * 2.3 + 1)));
        e.setRoll(e.getRoll() + (float) (p * 0.8 * Math.sin(t * 1.3 + 2)));
    }

    public void render(GuiGraphics g, DeltaTracker delta) {
        float partial = delta.getGameTimeDeltaPartialTick(false);
        frame.draw(g, kind, Mth.lerp(partial, coverWas, cover), partial);
    }

    /** At first the key is shown. */
    public void renderHint(GuiGraphics g) {
        if (!on || taken || since > HINT) return;
        float alpha = Mth.clamp(Math.min(since / 8f, (HINT - since) / 12f), 0, 1);
        if (alpha <= 0.03f) return;
        Keys.row(
                g,
                Minecraft.getInstance().font,
                g.guiWidth() / 2,
                g.guiHeight() - Keys.LOW,
                alpha,
                List.of(new Keys.Does(back, I18n.get("mce.chase.back"))));
    }
}
