package dev.mce.client.anim;

import static dev.mce.client.anim.FacePixels.apart;

import dev.mce.data.model.FaceDef.Box;
import java.util.List;

/**
 * Looks for eyes, brows and a mouth in the 8x8 pixels of a face (D24). It knows the usual kinds of faces;
 * for the rest the author marks the places in the editor (D57). What is not drawn is not made up.
 */
final class FaceFinder {
    /** What was found; a list is empty when there is nothing of the kind. */
    record Found(List<Box> eyes, List<Box> brows, List<Box> mouth) {
        static final Found NOTHING = new Found(List.of(), List.of(), List.of());
    }

    private FaceFinder() {}

    static Found find(int[][] face) {
        Found f = withWhites(face);
        return f != null ? f : plain(face);
    }

    /** Eyes with a white and an iris beside it, the usual kind. */
    private static Found withWhites(int[][] face) {
        for (int y = 2; y < 7; y++) {
            for (int x : new int[] {1, 0, 2}) {
                for (int white = x; white <= x + 1; white++) {
                    if (!eyes(face[y], x, white)) continue;
                    int tall = 1;
                    while (y + tall < 7 && tall < 3 && eyes(face[y + tall], x, white)) tall++;
                    if (looks(face, 2 * x + 1 - white, y, tall)) return whole(face, x, y, 2, tall);
                }
            }
        }
        return null;
    }

    private static boolean eyes(int[] line, int x, int white) {
        int dark = 2 * x + 1 - white, a = line[white], b = line[7 - white];
        boolean onSkin = x == 2 || apart(a, line[3]) > 60;
        return light(a) && light(b) && apart(a, line[dark]) > 90 && apart(b, line[7 - dark]) > 90 && onSkin;
    }

    /** An iris is painted; what goes on below in the same colour is a cheek, and then this is one eye, or a mask, or glasses. */
    private static boolean looks(int[][] face, int dark, int y, int tall) {
        int under = y + tall;
        return apart(face[y][dark], face[under][dark]) > 40 && apart(face[y][7 - dark], face[under][7 - dark]) > 40;
    }

    /** Eyes of one colour: a spot that differs from everything above, below and beside it. */
    private static Found plain(int[][] face) {
        for (int y = 3; y < 6; y++) {
            for (int wide = 2; wide >= 1; wide--) {
                for (int x = 1; x + wide <= 3; x++) {
                    for (int tall = 1; tall <= 2; tall++) {
                        if (spot(face, x, y, wide, tall)) return whole(face, x, y, wide, tall);
                    }
                }
            }
        }
        return Found.NOTHING;
    }

    private static boolean spot(int[][] face, int x, int y, int wide, int tall) {
        int eye = face[y][x];
        for (int row = y; row < y + tall; row++) {
            for (int c = x; c < x + wide; c++) {
                if (apart(face[row][c], eye) > 50 || apart(face[row][7 - c], eye) > 50) return false;
            }
            if (apart(face[row][x - 1], eye) < 70 || apart(face[row][x + wide], eye) < 70) return false;
        }
        for (int c = x; c < x + wide; c++) {
            if (apart(face[y - 1][c], eye) < 70 || apart(face[y + tall][c], eye) < 70) return false;
        }
        return true;
    }

    private static Found whole(int[][] face, int x, int y, int wide, int tall) {
        boolean brow =
                x > 0 && x < 2 && apart(face[y - 1][1], face[y][3]) > 90 && apart(face[y - 1][3], face[y][3]) < 60;
        // hair that hangs over one eye is no brow
        for (int c = x; c < x + wide; c++) brow &= apart(face[y - 1][c], face[y - 1][7 - c]) < 60;
        return new Found(
                both(new Box(x, y, wide, tall)),
                brow ? both(new Box(x, y - 1, wide, 1)) : List.of(),
                mouth(face, Math.min(7, y + tall + 1))); // the nose is right under the eyes
    }

    static List<Box> both(Box left) {
        return List.of(left, left.mirrored());
    }

    /** Two or four pixels of one colour in the middle that differ from what is beside them. */
    private static List<Box> mouth(int[][] face, int from) {
        for (int row = from; row < 8; row++) {
            for (int half = 1; half <= 2; half++) {
                int color = face[row][3];
                boolean one = true;
                for (int x = 4 - half; x < 4 + half; x++) one &= apart(face[row][x], color) < 50;
                if (one && apart(color, face[row][3 - half]) > 24 && apart(color, face[row][4 + half]) > 24)
                    return List.of(new Box(4 - half, row, 2 * half, 1));
            }
        }
        return List.of();
    }

    static boolean light(int c) {
        int x = c & 255, y = c >> 8 & 255, z = c >> 16 & 255;
        int low = Math.min(x, Math.min(y, z)), high = Math.max(x, Math.max(y, z));
        return low > 150 && high - low < 50;
    }
}
