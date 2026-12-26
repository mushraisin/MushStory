package dev.mce.runtime.timeline;

import dev.mce.data.model.Easing;
import java.util.List;
import java.util.Map;

/** Easing curves for timeline segments (DATA_FORMAT §7.1). */
public final class Eases {
    private Eases() {}

    /** Maps segment progress {@code u} in [0,1] to eased progress. Unknown custom curves are linear. */
    public static double apply(Easing e, Map<String, List<Double>> curves, double u) {
        u = Math.max(0, Math.min(1, u));
        return switch (e.kind()) {
            case LINEAR -> u;
            case STEP -> u < 1 ? 0 : 1;
            case EASE_IN -> u * u * u;
            case EASE_OUT -> 1 - Math.pow(1 - u, 3);
            case EASE_IN_OUT -> u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2;
            case SMOOTH -> u * u * (3 - 2 * u);
            case CUSTOM -> {
                List<Double> c = curves.get(e.curve());
                yield c == null ? u : bezier(c.get(0), c.get(1), c.get(2), c.get(3), u);
            }
        };
    }

    /** CSS-style cubic bezier through (0,0), (x1,y1), (x2,y2), (1,1): solve x(s)=u, return y(s). */
    static double bezier(double x1, double y1, double x2, double y2, double u) {
        double s = u;
        for (int i = 0; i < 8; i++) {
            double x = cubic(x1, x2, s) - u;
            double d = derivative(x1, x2, s);
            if (Math.abs(x) < 1e-6 || Math.abs(d) < 1e-6) break;
            s = Math.max(0, Math.min(1, s - x / d));
        }
        return cubic(y1, y2, s);
    }

    private static double cubic(double p1, double p2, double s) {
        double m = 1 - s;
        return 3 * m * m * s * p1 + 3 * m * s * s * p2 + s * s * s;
    }

    private static double derivative(double p1, double p2, double s) {
        double m = 1 - s;
        return 3 * m * m * p1 + 6 * m * s * (p2 - p1) + 3 * s * s * (1 - p2);
    }

    /** Between two values with given speeds (per tick) at both ends; {@code h} ticks apart. */
    public static double hermite(double a, double va, double b, double vb, double h, double u) {
        double u2 = u * u, u3 = u2 * u;
        return (2 * u3 - 3 * u2 + 1) * a + (u3 - 2 * u2 + u) * h * va + (3 * u2 - 2 * u3) * b + (u3 - u2) * h * vb;
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Shortest-path angle interpolation in degrees. */
    public static float lerpAngle(float a, float b, double t) {
        double d = ((b - a) % 360 + 540) % 360 - 180;
        return (float) (a + d * t);
    }
}
