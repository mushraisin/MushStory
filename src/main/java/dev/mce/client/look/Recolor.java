package dev.mce.client.look;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;

/**
 * Another colour for a picture, dot by dot (D197): shapes and light stay as they are.
 *
 * @param turn of the colour, -180 to 180
 * @param rich 0 grey, 1 as it is, 2 twice as colourful
 * @param light 0 black, 1 as it is, 2 twice as light
 */
public record Recolor(float turn, float rich, float light) {
    public static final Recolor NONE = new Recolor(0, 1, 1);

    public byte[] of(byte[] png) throws IOException {
        try (NativeImage image = NativeImage.read(png)) {
            for (int y = 0; y < image.getHeight(); y++)
                for (int x = 0; x < image.getWidth(); x++) {
                    int c = image.getPixelRGBA(x, y); // aabbggrr
                    if (c >>> 24 == 0) continue;
                    int rgb = of((c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
                    image.setPixelRGBA(x, y, c & 0xFF000000 | (rgb & 255) << 16 | rgb & 0xFF00 | rgb >> 16 & 255);
                }
            return image.asByteArray();
        }
    }

    /** One colour, {@code rrggbb}. */
    public int of(int rgb) {
        float r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        // turned about the grey line: what is light stays as light
        double a = Math.toRadians(turn), cos = Math.cos(a), sin = Math.sin(a);
        double grey = 0.299 * r + 0.587 * g + 0.114 * b;
        double i = 0.596 * r - 0.274 * g - 0.322 * b, q = 0.211 * r - 0.523 * g + 0.312 * b;
        double i2 = (i * cos - q * sin) * rich, q2 = (i * sin + q * cos) * rich;
        return dot(grey + 0.956 * i2 + 0.621 * q2) << 16
                | dot(grey - 0.272 * i2 - 0.647 * q2) << 8
                | dot(grey - 1.106 * i2 + 1.703 * q2);
    }

    private int dot(double v) {
        return (int) Math.round(Math.clamp(v * light, 0, 255));
    }
}
