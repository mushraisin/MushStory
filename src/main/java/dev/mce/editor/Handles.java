package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.scene.BlockTops;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Contact;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Prop;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Grip;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Place;
import dev.mce.runtime.timeline.Pose;
import dev.mce.runtime.timeline.PropPath;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Round handles over the characters and things of a scene (D37): pull one to move it, with the right
 * button to turn it. The moment under the time mark gets a key when it has none.
 */
final class Handles {
    /** What the handles work on. */
    record Host(
            DocTree tree,
            Supplier<SceneTimeline> scene,
            Supplier<AnchorFrame> place,
            IntSupplier clock,
            Runnable remember,
            BiConsumer<Integer, Integer> select,
            Runnable changed) {
        JsonObject doc() {
            return tree.doc;
        }

        SceneTimeline line() {
            return scene.get();
        }

        AnchorFrame frame() {
            return place.get();
        }

        int time() {
            return clock.getAsInt();
        }
    }

    private record Handle(int track, String id, boolean thing, Vec3 at, float x, float y) {}

    private static final float RADIUS = 8;
    private static final double FAR = 64;

    private final Host host;
    private final Projection screen;
    private List<Handle> all = List.of();
    private Handle held;
    private boolean turning, moved;
    /** Which key is changed; what was done is told when it is let go. */
    private Placing placing;

    private final Consumer<Placing> done;
    private double fromX, fromY;
    private StateKey now;
    private final Arrows arrows = new Arrows();
    private boolean axis; // an arrow or a ring is pulled
    private int picked = -1;
    /** How everybody stood in the last frame. */
    Map<String, Touches.Body> bodies = Map.of();

    Handles(Host host, Projection screen, Consumer<Placing> done) {
        this.done = done;
        this.host = host;
        this.screen = screen;
    }

    boolean busy() {
        return held != null;
    }

    boolean over(Screen s, double mx, double my) {
        return at(mx, my) != null || onArrows(s, mx, my) != null || body(s, mx, my) != null;
    }

    void release() {
        held = null;
        axis = false;
        arrows.release();
        Placing p = placing;
        placing = null;
        if (p != null) done.accept(p);
    }

    boolean key(int code) {
        return chosen() != null && arrows.key(code);
    }

    /** The one whose track is picked. */
    private Handle chosen() {
        return all.stream().filter(h -> h.track == picked).findFirst().orElse(null);
    }

    private Handle onArrows(Screen s, double mx, double my) {
        Handle h = chosen();
        return h != null && arrows.over(sight(s), local(h), h.thing, mx, my) ? h : null;
    }

    private Sight sight(Screen s) {
        return new PlaceSight(s, screen, host.frame());
    }

    private V3 local(Handle h) {
        return host.frame().toLocal(new V3(h.at.x, h.at.y, h.at.z));
    }

    // --- where they are ---

    PropPath.Ties ties() {
        PropPath.Ties rough = host.line().props().rough();
        return new PropPath.Ties() {
            @Override
            public Optional<Place> body(String who, Optional<Contact> at, double time) {
                Touches.Body b = bodies.get(who);
                if (b == null) return rough.body(who, at, time);
                return Optional.of(at.map(spot -> Grip.of(b, spot))
                        .orElseGet(() -> new Place(b.feet(), Place.turn(new V3(0, b.yaw(), 0)))));
            }

            @Override
            public V3 top(V3 block) {
                return BlockTops.top(host.frame(), block);
            }
        };
    }

    /** Only those in the picture, over {@code bottom}; ones at the same place stand side by side. */
    private void find(Screen s, int bottom) {
        all = new ArrayList<>();
        if (host.line() == null) return;
        JsonArray tracks = SceneKeys.tracks(host.doc());
        for (int i = 0; i < tracks.size(); i++) {
            JsonObject t = tracks.get(i).getAsJsonObject();
            if (!t.has("target") || t.has("muted") && t.get("muted").getAsBoolean()) continue;
            String type = t.get("type").getAsString(), id = t.get("target").getAsString();
            V3 at = middle(type, id).orElse(null);
            if (at == null) continue;
            V3 w = host.frame().toWorld(at);
            Vec3 world = new Vec3(w.x(), w.y(), w.z());
            Projection.Spot p = screen.of(s.width, s.height, world);
            float x = s.width / 2f + p.x(), y = s.height / 2f + p.y();
            if (p.behind() || y > bottom - RADIUS || y < 0 || x < 0 || x > s.width) continue;
            for (Handle h : all) if (Math.hypot(h.x - x, h.y - y) < 2 * RADIUS) x = h.x + 2 * RADIUS + 3;
            all.add(new Handle(i, id, type.equals("prop"), world, Projection.snap(x), Projection.snap(y)));
        }
    }

    private Optional<V3> middle(String type, String id) {
        SceneTimeline line = host.line();
        return switch (type) {
            case "prop" -> line.props().middle(id, host.time(), ties());
            case "actor" ->
                line.actor(id, host.time())
                        .map(p -> new V3(p.pos().x(), p.pos().y() + 1, p.pos().z()));
            default -> Optional.empty();
        };
    }

    private Handle at(double mx, double my) {
        Handle best = null;
        double near = RADIUS + 2;
        for (Handle h : all) {
            double far = Math.hypot(mx - h.x, my - h.y);
            if (far >= near) continue;
            near = far;
            best = h;
        }
        return best;
    }

    /** Whoever is seen under the mouse, the nearest one. */
    private Handle body(Screen s, double mx, double my) {
        Handle best = null;
        double near = FAR;
        for (Handle h : all) {
            Touches.Body b = h.thing ? null : bodies.get(h.id);
            if (b == null) continue;
            V3 f = b.feet();
            float[] low = sight(s).spot(new Vector3f((float) f.x(), (float) f.y(), (float) f.z()));
            float[] high = sight(s).spot(new Vector3f((float) f.x(), (float) f.y() + 1.9f, (float) f.z()));
            if (low == null || high == null) continue;
            double tall = Math.hypot(low[0] - high[0], low[1] - high[1]), up = (low[1] - my) / Math.max(1, low[1] - high[1]);
            double x = low[0] + (high[0] - low[0]) * up, far = h.at.distanceTo(screen.eye());
            if (up < 0 || up > 1 || Math.abs(mx - x) > tall * 0.17 || far >= near) continue;
            near = far;
            best = h;
        }
        return best;
    }

    // --- pulling ---

    boolean grab(Screen s, double mx, double my, int button) {
        held = at(mx, my);
        if (held == null) {
            held = onArrows(s, mx, my);
            axis = held != null;
            if (axis) arrows.take(sight(s), local(held), held.thing, mx, my);
            else held = body(s, mx, my);
        }
        if (held == null) return false;
        fromX = mx;
        fromY = my;
        turning = button == 1;
        moved = false;
        host.select.accept(held.track, keyNow());
        return true;
    }

    /** The key at the time mark, or the only one there is. */
    private int keyNow() {
        int now = SceneKeys.keyAt(host.doc(), held.track, host.time());
        return now < 0 && SceneKeys.keys(host.doc(), held.track).size() == 1 ? 0 : now;
    }

    void drag(Screen s, double mx, double my) {
        if (!moved) {
            if (Math.hypot(mx - fromX, my - fromY) < 2) return; // a click only picks it
            moved = true;
            host.remember.run();
            begin();
            if (axis) arrows.begin(new Arrows.From(now.pos(), now.rot(), now.tie()));
        }
        JsonObject k = placing.key;
        V3 pos = now.pos(), rot = now.rot();
        if (axis) {
            arrows.drag(k, mx, my);
            host.changed.run();
            return;
        }
        boolean even = Mods.ctrl();
        if (turning) {
            double yaw = rot.y() + (mx - fromX) * 0.8, pitch = rot.x();
            if (Mods.shift() && held.thing) pitch += (my - fromY) * 0.8;
            k.add("rot", SceneKeys.vec(pitch, even ? snap(yaw, 15) : yaw, rot.z()));
        } else {
            V3 by = now.tie().back(way(s, mx, my));
            double x = pos.x() + by.x(), y = pos.y() + by.y(), z = pos.z() + by.z();
            k.add("pos", even ? SceneKeys.vec(snap(x, 0.25), snap(y, 0.25), snap(z, 0.25)) : SceneKeys.vec(x, y, z));
        }
        host.changed.run();
    }

    private static double snap(double v, double step) {
        return Math.round(v / step) * step;
    }

    /** Takes the state at this moment, and finds or makes the key to change. */
    private void begin() {
        Handle h = held;
        int time = host.time();
        now = StateKey.of(host.line(), h.id, h.thing, time, ties());
        List<JsonObject> keys = new ArrayList<>();
        for (JsonElement e : SceneKeys.keys(host.doc(), h.track)) keys.add(e.getAsJsonObject());
        placing = new Placing(h.track, keys, time, () -> now.put(host.doc(), host.line(), h.track, h.id, h.thing, time));
        host.select.accept(h.track, keyNow());
    }

    /** A key at the time mark that says what is so already; it can be changed then. */
    JsonObject here(int track, String id, boolean thing) {
        int time = host.time();
        return StateKey.of(host.line(), id, thing, time, ties()).put(host.doc(), host.line(), track, id, thing, time);
    }

    /** How far it goes, in scene space: over the ground, or with Shift up and down. */
    private V3 way(Screen s, double mx, double my) {
        Vec3 a = hit(s, fromX, fromY), b = hit(s, mx, my);
        AnchorFrame f = host.frame();
        V3 from = f.toLocal(new V3(a.x, a.y, a.z)), to = f.toLocal(new V3(b.x, b.y, b.z));
        return Mods.shift() ? new V3(0, to.y() - from.y(), 0) : new V3(to.x() - from.x(), 0, to.z() - from.z());
    }

    private Vec3 hit(Screen s, double mx, double my) {
        Vec3 ray = screen.ray(mx / s.width, my / s.height), eye = screen.eye(), out = held.at.subtract(eye);
        // seen from the side the ground is only a line, so then it goes across the view
        boolean level = Math.abs(out.normalize().y) < 0.12;
        Vec3 normal = Mods.shift() || level ? new Vec3(out.x, 0, out.z).normalize() : new Vec3(0, 1, 0);
        double down = ray.dot(normal), far = Math.abs(down) < 1e-3 ? FAR : out.dot(normal) / down;
        return eye.add(ray.scale(far < 0 ? FAR : Math.min(FAR, far)));
    }

    // --- drawing ---

    void render(Screen s, GuiGraphics g, Font font, int track, int bottom, double mx, double my) {
        picked = track;
        find(s, bottom);
        Handle chosen = chosen();
        if (chosen != null && (held == null || axis)) arrows.render(g, sight(s), local(chosen), chosen.thing, mx, my);
        Handle over = held != null ? held : at(mx, my);
        if (over == null && (chosen == null || onArrows(s, mx, my) == null)) over = body(s, mx, my);
        Map<String, Lamp> lamps = lamps(s, g, track);
        for (Handle h : all) {
            if (axis && held != null) break; // only the arrow that is pulled
            boolean hot = over != null && over.track == h.track, picked = h.track == track;
            float x = h.x, y = h.y, r = hot ? RADIUS + 1 : RADIUS;
            int color = hot || picked ? Ui.gold() : Ui.soft();
            Ui.disc(g, x, y, r, Ui.fade(Ui.deep(0xE6), hot ? 1 : 0.75f));
            Ui.ring(g, x, y, r, 1, 0, 360, color);
            Lamp lamp = h.thing ? lamps.get(h.id) : null;
            if (lamp != null) Icon.SPARK.draw(g, x, y, 9, 0, 0xFF000000 | lamp.color(), false);
            else (h.thing ? Icon.THING : Icon.NPC).draw(g, x, y, 9, 0, color, false);
            if (hot && held == null) hint(s, g, font, h, x, y);
        }
    }

    /** The lights as they are now; where they shine is drawn. */
    private Map<String, Lamp> lamps(Screen s, GuiGraphics g, int track) {
        Map<String, Lamp> out = new HashMap<>();
        for (Handle h : all) {
            if (!h.thing) continue;
            host.line()
                    .props()
                    .at(h.id, host.time(), ties())
                    .ifPresent(seen -> seen.light().ifPresent(l -> {
                        out.put(h.id, l);
                        V3 middle = host.line().props().all().stream()
                                .filter(p -> p.id().equals(h.id))
                                .findFirst()
                                .map(Prop::turnsAround)
                                .orElse(V3.ZERO);
                        LampSight.render(g, s, screen, host.frame(), seen.origin(), middle, l, h.track == track);
                    }));
        }
        return out;
    }

    private void hint(Screen s, GuiGraphics g, Font font, Handle h, float x, float y) {
        Component how = Component.translatable("mce.editor.handle");
        String who = Script.who(host.tree, h.id);
        int w = Math.max(font.width(who), font.width(how)) + 10;
        int left = Mth.clamp(Math.round(x) - w / 2, 2, s.width - w - 2), top = Math.max(2, Math.round(y) - 38);
        Ui.panel(g, left, top, left + w, top + 25);
        g.drawString(font, who, left + 5, top + 4, Ui.gold());
        g.drawString(font, how, left + 5, top + 14, Ui.soft());
    }
}
