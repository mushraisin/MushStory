package dev.mce.editor;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** A picture for particles from a file of the author (D61); a large one is made smaller. */
record EffectPick(String name, byte[] png) {
    private static final int LARGEST = 256;
    private static final long LARGEST_FILE = 16 * 1024 * 1024;

    /** The message of the exception is a translation key. */
    static EffectPick read(Path file) throws IOException {
        String id = NewVariable.id(file.getFileName().toString().replaceAll("\\.[^.]*$", ""), "story");
        String name = id == null ? "picture" : id.substring(id.indexOf(':') + 1);
        if (!Files.isRegularFile(file) || Files.size(file) > LARGEST_FILE)
            throw new IOException("mce.editor.effect.bad");
        try (NativeImage image = NativeImage.read(Files.readAllBytes(file))) {
            int w = image.getWidth(), h = image.getHeight(), most = Math.max(w, h);
            String cut = name.length() > 40 ? name.substring(0, 40) : name;
            if (most <= LARGEST) return new EffectPick(cut, image.asByteArray());
            int to = Math.max(1, w * LARGEST / most), tall = Math.max(1, h * LARGEST / most);
            try (NativeImage small = new NativeImage(to, tall, false)) {
                image.resizeSubRectTo(0, 0, w, h, small);
                return new EffectPick(cut, small.asByteArray());
            }
        } catch (IOException | RuntimeException e) {
            throw new IOException("mce.editor.effect.bad", e);
        }
    }
}
