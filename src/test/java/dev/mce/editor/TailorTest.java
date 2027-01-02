package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import dev.mce.core.PngNote;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.IntBinaryOperator;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** The wardrobe puts together what its painter would have painted (D260). */
class TailorTest {
    private static BufferedImage picture(String at) throws IOException {
        try (InputStream in = TailorTest.class.getResourceAsStream(at)) {
            return ImageIO.read(in);
        }
    }

    private static IntBinaryOperator dots(BufferedImage i) {
        return i::getRGB;
    }

    private static Tailor tailor() throws IOException {
        try (InputStream in = TailorTest.class.getResourceAsStream("/assets/mce/wardrobe.json")) {
            JsonArray all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
            return new Tailor(all, dots(picture("/assets/mce/textures/gui/wardrobe/pieces.png")));
        }
    }

    private static Dress.Worn w(String piece, Integer... colours) {
        return new Dress.Worn(piece, List.of(colours));
    }

    private static final Dress LOOK = new Dress("", true, 0xF2CDB0, 0xB4552B, 0x4F9A62, List.of(
            w("hat/brim", 0x46342C, 0xB03A3E, 0xD6AC4C), w("face/woman_freckles"), w("top/blouse", 0xE6DABE, 0xB03A3E),
            w("legs/trousers", 0x6B4A34), w("shoes/boots_buckle", 0x6E4630, 0xD6AC4C), w("over/vest", 0x2F6E74, 0xD6AC4C),
            w("belt/belt_pouch", 0x84583A, 0xD6AC4C), w("hair/side_braid", 0xC08040)));

    /** Empty, or below a dot of the outer layer, where a shade nobody sees may differ. */
    private static boolean covered(BufferedImage i, int x, int y) {
        if (i.getRGB(x, y) >>> 24 == 0) return true;
        if (y < 16) return x < 32 && i.getRGB(x + 32, y) >>> 24 != 0;
        if (y < 32) return i.getRGB(x, y + 16) >>> 24 != 0;
        return y >= 48 && x >= 16 && x < 48 && i.getRGB(x < 32 ? x - 16 : x + 16, y) >>> 24 != 0;
    }

    private static int far(int a, int b) {
        int out = a >>> 24 == b >>> 24 ? 0 : 999;
        for (int i = 0; i < 24; i += 8) out += Math.abs((a >> i & 255) - (b >> i & 255));
        return out;
    }

    @Test
    void itIsTheSamePicture() throws IOException {
        int[] made = tailor().sew(LOOK, null);
        BufferedImage painted = picture("/dress.png");
        int other = 0, shades = 0;
        StringBuilder where = new StringBuilder();
        for (int i = 0; i < made.length; i++) {
            int x = i % 64, y = i / 64, far = far(made[i], painted.getRGB(x, y));
            if (far == 0 || covered(painted, x, y)) continue;
            // a hat here does not know where hair hangs out below it, so its shade may fall one tone deeper or not at all
            if (far < 90) shades++;
            else if (other++ < 8) where.append(x).append(',').append(y).append(' ');
        }
        assertEquals(0, other, "other dots: " + where);
        assertTrue(shades < 40, "other shades: " + shades);
    }

    @Test
    void aHatHidesTheHairOfASkinBelow() throws IOException {
        int[] below = tailor().sew(LOOK.with(List.of(w("face/woman"), w("hair/long"))), null);
        int[] made = tailor().sew(new Dress("x:y", true, 0, 0, 0, List.of(w("hat/hood", 0x334455, 0x999999))), (x, y) -> below[y * 64 + x]);
        int left = 0;
        for (int i = 0; i < made.length; i++) if (made[i] >>> 24 != 0) left++;
        assertTrue(left > 1600, "the body is gone: " + left);
        assertEquals(0xFF334455, Tailor.ramp(0x334455, 1)[4] | 0xFF000000);
    }

    @Test
    void everyPieceCanBeWorn() throws IOException {
        Tailor t = tailor();
        for (String kind : Tailor.KINDS) {
            assertTrue(t.of(kind).size() > 3, kind);
            for (Tailor.Piece p : t.of(kind)) {
                int seen = 0;
                for (int c : t.sew(new Dress("", false, 0xF2CDB0, 0x6B4230, 0x3E86C0, List.of(w(p.id(), 1, 2, 3))), null)) if (c != 0) seen++;
                assertTrue(seen > 3, p.id());
            }
        }
    }

    @Test
    void thePictureKnowsWhatItIsMadeOf() throws IOException {
        byte[] png;
        try (InputStream in = TailorTest.class.getResourceAsStream("/dress.png")) {
            png = in.readAllBytes();
        }
        byte[] noted = PngNote.put(png, "mce-dress", LOOK.text());
        assertEquals(LOOK, Dress.read(PngNote.read(noted, "mce-dress").orElseThrow()).orElseThrow());
        assertEquals(64, ImageIO.read(new ByteArrayInputStream(noted)).getWidth());
        assertTrue(PngNote.read(png, "mce-dress").isEmpty());
    }
}
