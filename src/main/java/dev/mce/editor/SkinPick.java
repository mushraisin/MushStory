package dev.mce.editor;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.runtime.net.AssetPayloads;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;

/** A skin from a file on the author's computer (D56): any PNG skin, old ones and finer ones too. */
record SkinPick(String name, byte[] png, boolean slim) {
    private static final long LARGEST_FILE = 4 * 1024 * 1024;

    /** Reads a dropped or chosen file; the message of the exception is a translation key. */
    static SkinPick read(Path file) throws IOException {
        String called = file.getFileName().toString().replaceAll("\\.[^.]*$", "");
        String id = NewVariable.id(called, "story");
        String name = id == null ? "skin" : id.substring(id.indexOf(':') + 1);
        if (!Files.isRegularFile(file) || Files.size(file) > LARGEST_FILE) throw new IOException("mce.editor.skin.bad");
        NativeImage image;
        try {
            image = NativeImage.read(Files.readAllBytes(file));
        } catch (IOException | RuntimeException e) {
            throw new IOException("mce.editor.skin.bad", e);
        }
        try {
            boolean old = image.getHeight() * 2 == image.getWidth();
            if (!AssetPayloads.skinSize(image.getWidth(), old ? image.getWidth() : image.getHeight()))
                throw new IOException("mce.editor.skin.bad");
            if (old) {
                NativeImage whole = whole(image);
                image.close();
                image = whole;
            }
            byte[] png = image.asByteArray();
            if (png.length > AssetPayloads.MAX_BYTES) throw new IOException("mce.editor.skin.heavy");
            NativeImage seen = image;
            boolean slim = !old && slim(image.getWidth() / 64, (x, y) -> seen.getPixelRGBA(x, y) >>> 24);
            return new SkinPick(name.length() > 40 ? name.substring(0, 40) : name, png, slim);
        } finally {
            image.close();
        }
    }

    /** Slim arms leave the last two columns of the right arm empty. */
    static boolean slim(int scale, IntBinaryOperator alpha) {
        for (int x = 54 * scale; x < 56 * scale; x++)
            for (int y = 20 * scale; y < 32 * scale; y++) if (alpha.applyAsInt(x, y) != 0) return false;
        return true;
    }

    /** Skins from before 1.8 have one arm and one leg: the other ones are the same, mirrored. */
    private static NativeImage whole(NativeImage old) {
        int s = old.getWidth() / 64;
        NativeImage out = new NativeImage(64 * s, 64 * s, true);
        out.copyFrom(old);
        int[][] parts = {
            {4, 16, 16, 32, 4, 4}, {8, 16, 16, 32, 4, 4}, {0, 20, 24, 32, 4, 12}, {4, 20, 16, 32, 4, 12},
            {8, 20, 8, 32, 4, 12}, {12, 20, 16, 32, 4, 12}, {44, 16, -8, 32, 4, 4}, {48, 16, -8, 32, 4, 4},
            {40, 20, 0, 32, 4, 12}, {44, 20, -8, 32, 4, 12}, {48, 20, -16, 32, 4, 12}, {52, 20, -8, 32, 4, 12},
        };
        for (int[] p : parts) out.copyRect(p[0] * s, p[1] * s, p[2] * s, p[3] * s, p[4] * s, p[5] * s, true, false);
        clearSolidHat(out, s);
        return out;
    }

    /** A hat without a single hole is only the background of an old picture. */
    private static void clearSolidHat(NativeImage image, int s) {
        for (int x = 32 * s; x < 64 * s; x++)
            for (int y = 0; y < 16 * s; y++) if (image.getPixelRGBA(x, y) >>> 24 < 128) return;
        image.fillRect(32 * s, 0, 32 * s, 16 * s, 0);
    }

    /** Opens the file window of the system for a skin or a 3D model; the game goes on meanwhile. */
    static void ask(Consumer<List<Path>> then, Runnable after) {
        String[] ends = {"*.png", "*.bbmodel", "*.json"};
        FileWindow.ask("mce.editor.skin.pick", "PNG, Blockbench", ends, then, after);
    }
}
