package dev.mce.runtime.authoring;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class SkinFilesTest {
    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void takesOnlyPicturesOfTheSizeOfASkin() throws IOException {
        assertTrue(SkinFiles.isSkin(png(64, 64)));
        assertTrue(SkinFiles.isSkin(png(128, 128)));
        assertFalse(SkinFiles.isSkin(png(64, 32)));
        assertFalse(SkinFiles.isSkin(png(100, 100)));
        assertFalse(
                SkinFiles.isSkin("not a picture at all, only words".repeat(3).getBytes(StandardCharsets.UTF_8)));
        assertFalse(SkinFiles.isSkin(new byte[0]));
    }
}
