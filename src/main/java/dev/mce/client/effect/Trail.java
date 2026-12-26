package dev.mce.client.effect;

import dev.mce.runtime.timeline.Place;
import java.util.TreeMap;

/** Where an effect was at each moment (D61): what it left behind stays there. */
public final class Trail {
    private static final int LONGEST = 1600;

    private final TreeMap<Double, Place> places = new TreeMap<>();

    public void put(double age, Place at) {
        // a few in a tick are enough, and the newest is always right
        Double before = places.lowerKey(age);
        Double older = before == null ? null : places.lowerKey(before);
        if (older != null && age - older < 0.5) places.remove(before);
        places.put(age, at);
        if (places.size() > LONGEST) places.pollFirstEntry();
    }

    /** Whether nothing is known about that moment. */
    public boolean gap(double age) {
        Double before = places.floorKey(age), after = places.ceilingKey(age);
        return (before == null || age - before > 1.5) && (after == null || after - age > 1.5);
    }

    boolean isEmpty() {
        return places.isEmpty();
    }

    Place at(double age) {
        var a = places.floorEntry(age);
        var b = places.ceilingEntry(age);
        if (a == null) return b.getValue();
        if (b == null || b.getKey() - a.getKey() < 1e-6) return a.getValue();
        return a.getValue().towards(b.getValue(), (age - a.getKey()) / (b.getKey() - a.getKey()));
    }
}
