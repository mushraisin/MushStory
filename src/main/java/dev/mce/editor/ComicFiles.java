package dev.mce.editor;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Pictures of the author for a comic (D108). */
final class ComicFiles {
    private static final int MOST = 512;

    private ComicFiles() {}

    /** A large picture is made smaller, so that it goes to the others quickly. */
    static byte[] small(Path file) throws IOException {
        byte[] b = Files.readAllBytes(file);
        var p = dev.mce.client.look.Raster.decode(b, b.length);
        try {
            double k = Math.min(1, MOST / (double) Math.max(p.width(), p.height()));
            int w = Math.max(1, (int) (p.width() * k)), h = Math.max(1, (int) (p.height() * k));
            try (NativeImage out = new NativeImage(w, h, false)) {
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++) {
                        int i = ((int) ((y + 0.5) / k) * p.width() + (int) ((x + 0.5) / k)) * 4;
                        int c = 0xFF;
                        for (int n = 2; n >= 0; n--) c = c << 8 | few(p.rgba().get(i + n) & 255);
                        out.setPixelRGBA(x, y, c);
                    }
                return out.asByteArray();
            }
        } finally {
            p.free();
        }
    }

    private static int few(int c) {
        return Math.round(c / 255f * 31) * 255 / 31;
    }
}
