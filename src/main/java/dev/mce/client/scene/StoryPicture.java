package dev.mce.client.scene;

import dev.mce.data.model.Enums;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.timeline.PictureLayer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;

/** The look a story gave to the game itself, outside of scenes (D60): it comes and goes smoothly. */
public final class StoryPicture {
    /** @param from ticks when it came; {@code until} when it begins to go, {@code out} how long that takes */
    private record Shown(PictureLayer layer, double from, int in, double until, int out) {
        double weight(double now) {
            double a = in == 0 ? 1 : Mth.clamp((now - from) / in, 0, 1);
            double b = out == 0 ? (now < until ? 1 : 0) : 1 - Mth.clamp((now - until) / out, 0, 1);
            double u = Math.min(a, b);
            return layer.weight() * u * u * (3 - 2 * u);
        }
    }

    /** A look one part of the game has put on until it takes it off. */
    private static final class Held {
        private PictureLayer layer;
        private double from, was, to;
        private int blend = 1;

        double weight(double now) {
            double t = Mth.clamp((now - from) / blend, 0, 1);
            return Mth.lerp(t * t * (3 - 2 * t), was, to);
        }
    }

    private final List<Shown> shown = new ArrayList<>();
    private final Map<String, Held> held = new HashMap<>();
    private long ticks;

    public void onPicture(KitPayloads.Picture p) {
        for (int i = 0; i < shown.size(); i++) {
            Shown s = shown.get(i);
            if (s.until > ticks) shown.set(i, new Shown(s.layer, s.from, s.in, ticks, p.blend()));
        }
        for (Enums.Look look : Enums.Look.values()) {
            if (p.look().filter(look.id::equals).isEmpty()) continue;
            double until = p.ticks() > 0 ? ticks + p.ticks() : Double.POSITIVE_INFINITY;
            shown.add(new Shown(new PictureLayer(look, p.power(), p.color()), ticks, p.blend(), until, p.blend()));
        }
    }

    /** A look beside that of the story, which stays; null takes it off again. */
    public void hold(String who, Enums.Look look, float weight, int blend) {
        Held h = held.get(who);
        if (h == null && look == null) return;
        if (h == null) held.put(who, h = new Held());
        h.was = h.weight(ticks);
        h.from = ticks;
        h.blend = Math.max(1, blend);
        h.to = look == null ? 0 : weight;
        if (look != null) h.layer = new PictureLayer(look, weight, PictureLayer.WHITE);
    }

    public void tick() {
        ticks++;
        held.values().removeIf(h -> h.to == 0 && h.weight(ticks) == 0);
        shown.removeIf(s -> ticks > s.until + s.out);
    }

    public void reset() {
        shown.clear();
        held.clear();
    }

    List<PictureLayer> layers(float partial) {
        double now = ticks + partial;
        List<PictureLayer> all = new ArrayList<>();
        for (Shown s : shown) all.add(new PictureLayer(s.layer.look(), s.weight(now), s.layer.color()));
        for (Held h : held.values()) all.add(new PictureLayer(h.layer.look(), h.weight(now), h.layer.color()));
        return PictureLayer.together(all);
    }
}
