package dev.mce.editor;

import dev.mce.runtime.anim.FacePlace;

/** How the numbers of a pose are counted and shown: by the field of a key and which of its three it is. */
final class Units {
    private Units() {}

    static double limit(String field, int axis) {
        return switch (field) {
            case "face" -> 1;
            case "rot" -> 360;
            case "facePos" -> axis == 2 ? 360 : FacePlace.FAR;
            case "faceSize" -> FacePlace.BIG;
            default -> 64;
        };
    }

    /** What pulling by one unit of the screen changes. */
    static double step(String field, int axis) {
        return switch (field) {
            case "face", "faceSize" -> 0.01;
            case "rot" -> 1;
            case "facePos" -> axis == 2 ? 1 : 0.05;
            default -> 0.25;
        };
    }

    /** What Ctrl rounds to; 0 for no rounding. */
    static double snap(String field, int axis) {
        return switch (field) {
            case "face" -> 0;
            case "faceSize" -> 0.25;
            case "rot" -> 15;
            case "facePos" -> axis == 2 ? 15 : 0.5;
            default -> 1;
        };
    }

    static boolean percent(String field) {
        return field.equals("face") || field.equals("faceSize");
    }

    static String show(String field, int axis, double v) {
        if (percent(field)) return Math.round(v * 100) + "%";
        String n = String.valueOf(Math.round(v * 10) / 10.0)
                .replaceFirst("\\.0$", "")
                .replaceFirst("^-0$", "0");
        return field.equals("rot") || field.equals("facePos") && axis == 2 ? n + "°" : n;
    }
}
