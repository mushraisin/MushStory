package dev.mce.client.play;

import dev.mce.data.model.Riddle.Rune.Shape;
import java.util.ArrayList;
import java.util.List;

/** Compares a drawing with a sign (D86): as clouds of points, so where one begins and which way does not matter. */
final class Drawn {
    record P(double x, double y) {}

    private static final int N = 40;
    /** The mean way between two clouds of the same sign is shorter; the size of a sign is 1. */
    static final double SAME = 0.085;

    private Drawn() {}

    static List<P> of(Shape shape) {
        List<P> out = new ArrayList<>();
        switch (shape) {
            case CIRCLE -> {
                for (int i = 0; i <= 48; i++) out.add(turn(i / 48.0, 0.5));
            }
            case TRIANGLE -> corners(out, 0.5, 0.04, 0.98, 0.9, 0.02, 0.9, 0.5, 0.04);
            case SQUARE -> corners(out, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0);
            case STAR -> {
                for (int i = 0; i <= 5; i++) out.add(turn(i * 2 / 5.0, 0.5));
            }
            case SPIRAL -> {
                for (int i = 0; i <= 90; i++) out.add(turn(i / 90.0 * 2.4, 0.03 + 0.47 * i / 90));
            }
            case BOLT -> corners(out, 0.68, 0, 0.2, 0.52, 0.78, 0.44, 0.32, 1);
            case WAVE -> {
                for (int i = 0; i <= 60; i++) out.add(new P(i / 60.0, 0.5 + 0.2 * Math.sin(i / 60.0 * Math.PI * 4)));
            }
            case INFINITY -> {
                for (int i = 0; i <= 60; i++) {
                    double t = i / 60.0 * Math.PI * 2;
                    out.add(new P(0.5 + 0.5 * Math.sin(t), 0.5 + 0.26 * Math.sin(2 * t)));
                }
            }
        }
        return out;
    }

    /** A point of a circle, from the top. */
    private static P turn(double part, double r) {
        double a = part * Math.PI * 2;
        return new P(0.5 + r * Math.sin(a), 0.5 - r * Math.cos(a));
    }

    private static void corners(List<P> out, double... xy) {
        for (int i = 0; i < xy.length; i += 2) out.add(new P(xy[i], xy[i + 1]));
    }

    /** Points at the same distance from one another along the line. */
    static List<P> even(List<P> line, int n) {
        double far = 0;
        for (int i = 1; i < line.size(); i++) far += far(line.get(i - 1), line.get(i));
        List<P> out = new ArrayList<>(List.of(line.get(0)));
        double step = far / (n - 1), gone = 0;
        for (int i = 1; i < line.size() && out.size() < n; i++) {
            P a = line.get(i - 1), b = line.get(i);
            double d = far(a, b);
            while (d > 0 && gone + d >= step * out.size() - 1e-9 && out.size() < n) {
                double t = (step * out.size() - gone) / d;
                out.add(new P(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t));
            }
            gone += d;
        }
        while (out.size() < n) out.add(line.get(line.size() - 1));
        return out;
    }

    private static double far(P a, P b) {
        return Math.hypot(a.x - b.x, a.y - b.y);
    }

    /** Made as large as 1 with its middle in the middle. */
    static List<P> fit(List<P> all) {
        double x0 = 9e9, y0 = 9e9, x1 = -9e9, y1 = -9e9;
        for (P p : all) {
            x0 = Math.min(x0, p.x);
            y0 = Math.min(y0, p.y);
            x1 = Math.max(x1, p.x);
            y1 = Math.max(y1, p.y);
        }
        double size = Math.max(1e-6, Math.max(x1 - x0, y1 - y0)), cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        return all.stream()
                .map(p -> new P(0.5 + (p.x - cx) / size, 0.5 + (p.y - cy) / size))
                .toList();
    }

    /** How unlike two drawings are: the mean way from the points of one to the other. */
    static double apart(List<P> a, List<P> b) {
        List<P> x = fit(even(a, N)), y = fit(even(b, N));
        double best = 9e9;
        for (int start = 0; start < N; start += 4)
            best = Math.min(best, Math.min(match(x, y, start), match(y, x, start)));
        return best / N;
    }

    /** Every point takes the nearest one nobody has taken. */
    private static double match(List<P> a, List<P> b, int start) {
        boolean[] taken = new boolean[N];
        double sum = 0;
        for (int k = 0; k < N; k++) {
            P p = a.get((start + k) % N);
            int near = -1;
            double least = 9e9;
            for (int j = 0; j < N; j++) {
                double d = taken[j] ? 9e9 : far(p, b.get(j));
                if (d < least) {
                    least = d;
                    near = j;
                }
            }
            taken[near] = true;
            sum += least * (1 - 0.5 * k / N); // the last ones have to take what is left
        }
        return sum;
    }

    /** Whether it is this sign and no other known one is nearer. */
    static boolean same(List<P> drawn, List<P> sign, boolean known) {
        double d = apart(drawn, sign);
        if (d > SAME) return false;
        if (known) for (Shape s : Shape.values()) if (apart(drawn, of(s)) < d - 1e-9) return false;
        return true;
    }
}
