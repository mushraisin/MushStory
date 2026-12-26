package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.ui.Mods;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Target;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Pose;
import dev.mce.runtime.timeline.TargetResolver;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Whose eyes the author looks through (D184): the camera of the scene, which is then led by hand, or eyes of their own
 * that fly anywhere and change nothing. Both are led the same way: W A S D and Q E fly, the picture is pulled to look
 * around, the wheel goes nearer.
 */
final class Eye {
    private static final double SLOW = 0.8, SLIDE = 6, NOTCH = 0.5; // blocks: a second, a screen, a notch of the wheel
    private static final long REST = 450; // ms without a move: the author has done it

    private final Handles.Host host;
    /** Hears what was done with the camera of the scene. */
    private final Consumer<Placing> done;

    private boolean free;
    /** Where the author looks from by themselves, in the space of the scene. */
    private ShotKeys.View own;

    private final Set<Integer> keys = new HashSet<>();
    private double flown;
    private long last, moved;
    // while the camera of the scene is led
    private Placing placing;
    private ShotKeys.View view;
    private V3 offset = V3.ZERO;
    private boolean held, pulled;
    private double fromX, fromY;

    Eye(Handles.Host host, Consumer<Placing> done) {
        this.host = host;
        this.done = done;
    }

    // --- whose eyes ---

    /** The author looks by themselves: they want to, or the scene has no camera yet. */
    boolean free() {
        return free || !filmed();
    }

    private boolean filmed() {
        return host.line() != null && host.line().hasCamera() && Shots.track(host.doc()) >= 0;
    }

    void free(boolean on) {
        end();
        if (on && !free()) own = seen();
        free = on;
    }

    /** What the picture is drawn from, when it is not the camera of the scene. */
    Optional<Pose> pose() {
        if (!free()) return Optional.empty();
        if (own == null) own = filmed() ? seen() : aside(seen());
        return Optional.of(new Pose(
                own.pos(), (float) own.pitch(), (float) own.yaw(), 0, own.fov(), Enums.Perspective.THIRD));
    }

    /** A few steps back from the eyes of the player, or their own head would hide the scene. */
    private ShotKeys.View aside(ShotKeys.View v) {
        double p = Math.toRadians(v.pitch()), y = Math.toRadians(v.yaw());
        V3 ahead = new V3(Math.cos(p) * Math.cos(y), -Math.sin(p), Math.cos(p) * Math.sin(y));
        for (double far = 4; far > 0; far--) {
            V3 at = new V3(v.pos().x() - ahead.x() * far, v.pos().y() - ahead.y() * far + 0.4, v.pos().z() - ahead.z() * far);
            if (!RoundWay.blocked(host.frame(), v.pos(), at)) return new ShotKeys.View(at, v.pitch(), v.yaw(), 0, v.fov());
        }
        return v;
    }

    /** What is seen now, in the space of the scene. */
    ShotKeys.View seen() {
        if (free() && own != null) return own;
        ShotKeys.View film = filmed() ? film(host.time()) : null;
        if (film != null) return film;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        AnchorFrame f = host.frame();
        var at = camera.getPosition();
        V3 pos = f.toLocal(new V3(at.x, at.y, at.z));
        return new ShotKeys.View(pos, camera.getXRot(), Mth.wrapDegrees(camera.getYRot() - f.yaw()), 0, 70);
    }

    /** What the camera of the scene sees at a moment, or null when it is somebody's eyes. */
    ShotKeys.View film(double time) {
        Pose p = host.line().throughEyes(time).isPresent()
                ? null
                : host.line().camera(time, resolver()).orElse(null);
        return p == null ? null : new ShotKeys.View(p.pos(), p.pitch(), p.yaw(), p.roll(), p.fov());
    }

    private TargetResolver resolver() {
        AnchorFrame f = host.frame();
        var p = Minecraft.getInstance().player.getEyePosition();
        return host.line().resolver(when -> Optional.of(f.toLocal(new V3(p.x, p.y, p.z))));
    }

    /** The author looks from there now. */
    void at(ShotKeys.View v) {
        end();
        own = v;
        free = true;
    }

    /** Looks at a place from not far away. */
    void to(V3 at) {
        ShotKeys.View now = seen();
        double p = Math.toRadians(now.pitch()), y = Math.toRadians(now.yaw()), far = 4;
        own = new ShotKeys.View(
                new V3(
                        at.x() - Math.cos(p) * Math.cos(y) * far,
                        at.y() + Math.sin(p) * far,
                        at.z() - Math.cos(p) * Math.sin(y) * far),
                now.pitch(),
                now.yaw(),
                0,
                70);
        free = true;
    }

    /** The camera of the scene can be led here: it is not somebody's eyes. */
    boolean leads() {
        return free() || host.line().throughEyes(host.time()).isEmpty();
    }

    // --- flying ---

    private static boolean flies(int code) {
        return switch (code) {
            case GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_E ->
                true;
            default -> false;
        };
    }

    boolean press(int code) {
        if (!flies(code) || !leads()) return false;
        if (keys.isEmpty()) flown = 0;
        keys.add(code);
        return true;
    }

    void lift(int code) {
        keys.remove(code);
    }

    /** Nothing is held any more, for example because another window opens. */
    void stop() {
        keys.clear();
        held = false;
        end();
    }

    boolean busy() {
        return held || !keys.isEmpty() || placing != null;
    }

    private int way(int forth, int back) {
        return (keys.contains(forth) ? 1 : 0) - (keys.contains(back) ? 1 : 0);
    }

    /** Once in a frame. */
    void frame() {
        long now = Util.getMillis();
        double by = Math.min(0.1, (now - last) / 1000.0);
        last = now;
        if (!keys.isEmpty()) {
            flown += by;
            double speed = Mods.shift() ? SLOW : Math.min(12, 3 + flown * 4);
            double x = way(GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_A),
                    y = way(GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_Q),
                    z = way(GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_S);
            if (x != 0 || y != 0 || z != 0) go(x * speed * by, 0, z * speed * by, y * speed * by);
        } else if (placing != null && !held && now - moved > REST) end();
    }

    boolean grab(double mx, double my) {
        if (!leads()) return false;
        held = true;
        pulled = false;
        fromX = mx;
        fromY = my;
        return true;
    }

    /** True when the picture was only clicked and not pulled. */
    boolean release() {
        boolean click = held && !pulled;
        held = false;
        if (pulled) end();
        pulled = false;
        return click;
    }

    boolean held() {
        return held;
    }

    void drag(Screen s, double mx, double my) {
        if (!pulled && Math.hypot(mx - fromX, my - fromY) < 2) return;
        pulled = true;
        double dx = (mx - fromX) / s.height, dy = (my - fromY) / s.height;
        fromX = mx;
        fromY = my;
        if (Mods.shift()) go(-dx * SLIDE, dy * SLIDE, 0, 0);
        else look(-dy, -dx);
    }

    void scroll(double by) {
        if (!leads() || by == 0) return;
        if (Mods.ctrl()) zoom(by);
        else go(0, 0, by * (Mods.shift() ? NOTCH / 4 : NOTCH), 0);
    }

    // --- one move ---

    private static V3 plus(V3 a, V3 b) {
        return new V3(a.x() + b.x(), a.y() + b.y(), a.z() + b.z());
    }

    /** Blocks to the right, up on the picture, into it, and straight up. */
    private void go(double right, double up, double forward, double sky) {
        ShotKeys.View v = begin();
        double p = Math.toRadians(v.pitch()), y = Math.toRadians(v.yaw());
        double cp = Math.cos(p), sp = Math.sin(p), cy = Math.cos(y), sy = Math.sin(y);
        write(
                new V3(
                        forward * cp * cy - right * sy + up * sp * cy,
                        up * cp - forward * sp + sky,
                        forward * cp * sy + right * cy + up * sp * sy),
                v.pitch(),
                v.yaw(),
                v.fov());
    }

    /** Turns by parts of the height of the picture; a camera that looks at somebody goes around them. */
    private void look(double down, double right) {
        ShotKeys.View v = begin();
        V3 aim = free() ? null : aim();
        if (aim == null) {
            double wide = Math.max(20, v.fov());
            write(V3.ZERO, Math.clamp(v.pitch() + down * wide, -89.9, 89.9), v.yaw() + right * wide, v.fov());
            return;
        }
        double x = v.pos().x() - aim.x(), y = v.pos().y() - aim.y(), z = v.pos().z() - aim.z();
        double flat = Math.hypot(x, z), far = Math.sqrt(flat * flat + y * y);
        double turn = Math.atan2(z, x) - right * Math.PI, high = Math.atan2(y, flat) + down * Math.PI * 0.6;
        high = Math.clamp(high, Math.toRadians(-80), Math.toRadians(85));
        V3 to = new V3(
                aim.x() + Math.cos(turn) * Math.cos(high) * far,
                aim.y() + Math.sin(high) * far,
                aim.z() + Math.sin(turn) * Math.cos(high) * far);
        write(
                new V3(to.x() - v.pos().x(), to.y() - v.pos().y(), to.z() - v.pos().z()),
                v.pitch(),
                v.yaw(),
                v.fov());
    }

    private void zoom(double by) {
        ShotKeys.View v = begin();
        write(V3.ZERO, v.pitch(), v.yaw(), Math.clamp(v.fov() - by * 3, 10, 140));
    }

    /** What the camera of the scene looks at, or null when it just looks somewhere. */
    private V3 aim() {
        JsonElement t = placing.key.get("target");
        if (t == null) return null;
        return Target.CODEC
                .parse(JsonOps.INSTANCE, t)
                .result()
                .flatMap(x -> resolver().resolve(x, host.time()))
                .orElse(null);
    }

    /** What the move goes from; the first one of the camera of the scene finds or makes its key. */
    private ShotKeys.View begin() {
        moved = Util.getMillis();
        if (free()) return own == null ? own = seen() : own;
        if (placing != null && placing.time == host.time()) {
            if (placing.key.has("target")) { // it turns by itself to what it looks at
                ShotKeys.View now = seen();
                view = new ShotKeys.View(view.pos(), now.pitch(), now.yaw(), view.roll(), view.fov());
            }
            return view;
        }
        end();
        host.remember().run();
        view = seen();
        int time = host.time(), track = Shots.track(host.doc());
        Shots.Shot s = Shots.at(host.doc(), time);
        placing = new Placing(
                track,
                s.keys(),
                time,
                () -> SceneKeys.key(host.doc(), track, ShotKeys.at(host.doc(), track, time, view)));
        JsonObject k = placing.key;
        if (!ShotKeys.follows(k)) view = new ShotKeys.View(vec(k, "pos", view.pos()), view.pitch(), view.yaw(), view.roll(), view.fov());
        if (!k.has("target")) {
            V3 r = vec(k, "rot", new V3(view.pitch(), view.yaw(), view.roll()));
            view = new ShotKeys.View(view.pos(), r.x(), r.y(), r.z(), view.fov());
        }
        offset = vec(k, "offset", V3.ZERO);
        return view;
    }

    private void write(V3 by, double pitch, double yaw, double fov) {
        if (free()) {
            own = new ShotKeys.View(plus(own.pos(), by), pitch, yaw, 0, fov);
            return;
        }
        JsonObject k = placing.key;
        view = new ShotKeys.View(plus(view.pos(), by), pitch, yaw, view.roll(), fov);
        if (ShotKeys.follows(k)) {
            offset = plus(offset, by);
            k.add("offset", SceneKeys.vec(offset.x(), offset.y(), offset.z()));
        } else {
            k.add("pos", SceneKeys.vec(view.pos().x(), view.pos().y(), view.pos().z()));
            if (!k.has("target")) k.add("rot", SceneKeys.vec(pitch, yaw, view.roll()));
        }
        ShotKeys.zoom(k, fov);
        host.changed().run();
    }

    /** What was done with the camera of the scene is one step, and is told. */
    private void end() {
        Placing p = placing;
        placing = null;
        if (p != null) done.accept(p);
    }

    static V3 vec(JsonObject key, String field, V3 other) {
        return key.has(field)
                ? V3.CODEC.parse(JsonOps.INSTANCE, key.get(field)).result().orElse(other)
                : other;
    }
}
