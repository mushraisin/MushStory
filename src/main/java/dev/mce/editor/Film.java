package dev.mce.editor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * Makes a film for the main menu out of any video (D71) with the program ffmpeg of the author's computer. Players
 * do not need it.
 */
final class Film {
    /** Longer ones are cut: the file goes into the modpack. */
    private static final int SECONDS = 120, LONGEST = 900;

    /** What became of it: a translation key of what went wrong, or null; and whether there was sound. */
    record Made(String trouble, boolean sound) {}

    private Film() {}

    static boolean video(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.matches(".*\\.(mp4|mkv|webm|mov|avi|gif|m4v|wmv)");
    }

    /** @param then on the render thread */
    static void make(Path from, Path film, Path sound, Consumer<Made> then) {
        Thread t = new Thread(
                () -> {
                    Made m = make(from, film, sound);
                    Minecraft.getInstance().execute(() -> then.accept(m));
                },
                "mce-film");
        t.setDaemon(true);
        t.start();
    }

    private static Made make(Path from, Path film, Path sound) {
        try {
            Files.createDirectories(film.getParent());
            Path part = film.resolveSibling("part.avi"), tone = sound.resolveSibling("part.ogg");
            String size = "scale='min(1280,iw)':-2,fps=24";
            boolean ok = run(from, SECONDS, "-an", "-vf", size, "-c:v", "mjpeg", "-pix_fmt", "yuvj420p", "-q:v", "5", "" + part);
            if (!ok) return new Made("mce.editor.menu.film_bad", false);
            Files.move(part, film, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            boolean heard = run(from, SECONDS, "-vn", "-c:a", "libvorbis", "-q:a", "4", "" + tone) && Files.size(tone) > 4096;
            if (heard) Files.move(tone, sound, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            else Files.deleteIfExists(tone);
            return new Made(null, heard);
        } catch (IOException e) {
            return new Made("mce.editor.menu.film_none", false); // there is no such program
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Made("mce.editor.menu.film_bad", false);
        }
    }

    /** Any file with sound in it as an OGG the game can play; null when that cannot be done here. */
    static byte[] tone(Path from) {
        try {
            Path to = Files.createTempFile("mce", ".ogg");
            try {
                boolean ok = run(from, LONGEST, "-vn", "-ac", "2", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "4", "" + to);
                return ok && Files.size(to) > 0 ? Files.readAllBytes(to) : null;
            } finally {
                Files.deleteIfExists(to);
            }
        } catch (IOException e) {
            return null; // there is no such program
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static boolean run(Path from, int seconds, String... how) throws IOException, InterruptedException {
        List<String> c = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-nostdin", "-t", "" + seconds));
        c.addAll(List.of("-i", from.toString()));
        c.addAll(List.of(how));
        Process p = new ProcessBuilder(c)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        if (p.waitFor(10, TimeUnit.MINUTES)) return p.exitValue() == 0;
        p.destroy();
        return false;
    }
}
