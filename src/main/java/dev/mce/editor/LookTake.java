package dev.mce.editor;

import dev.mce.client.look.LookFiles;
import dev.mce.client.look.Raster;
import dev.mce.client.sound.ClientSounds;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.util.FastColor;

/** Takes a file of the author into the look (D70), after looking whether the game can use it. */
final class LookTake {
    static final String[] PICTURES = {"*.png", "*.jpg", "*.jpeg", "*.bmp"};
    static final String[] FILMS = {"*.mp4", "*.webm", "*.mkv", "*.mov", "*.avi", "*.gif"};
    static final String[] TUNES = {"*.ogg", "*.wav"};

    private LookTake() {}

    static boolean picture(String name) {
        return name.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|bmp)");
    }

    static boolean tune(String name) {
        return name.toLowerCase(Locale.ROOT).matches(".*\\.(ogg|wav)");
    }

    /** A name every system and a resource pack can bear. */
    static String name(Path file) {
        String n = file.getFileName().toString().toLowerCase(Locale.ROOT);
        String safe = n.replaceAll("[^a-z0-9_.-]+", "_");
        return safe.startsWith(".") || safe.startsWith("_.")
                ? "file_" + Math.abs(n.hashCode()) + safe.substring(safe.lastIndexOf('.'))
                : safe;
    }

    /** @return the name it has in the look, or null when it is not a picture */
    static String picture(LookFiles files, Path from, String as) {
        try {
            byte[] b = Files.readAllBytes(from);
            Raster.decode(b, b.length).free();
            String to = as != null ? as : "pictures/" + name(from);
            files.write(to, b);
            return to;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static String tune(LookFiles files, Path from) {
        try {
            byte[] b = Files.readAllBytes(from);
            ClientSounds.open(b, false).close();
            String to = "music/" + name(from);
            files.write(to, b);
            return to;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static String hex(int argb) {
        return String.format(Locale.ROOT, "#%06x", argb & 0xFFFFFF);
    }

    static String hexWithAlpha(int alpha, int rgb) {
        return String.format(Locale.ROOT, "#%08x", FastColor.ARGB32.color(alpha, rgb));
    }
}
