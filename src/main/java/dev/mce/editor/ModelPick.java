package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.runtime.net.AssetPayloads;
import dev.mce.runtime.story.GeoFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * A 3D model from files on the author's computer (D59): one Blockbench project, or a geometry with its
 * picture and maybe animations, pulled in together.
 */
record ModelPick(String name, JsonObject geo, JsonObject moves, byte[] png, int left) {
    private static final long LARGEST_FILE = 32 * 1024 * 1024;
    private static final int WIDEST = 4096;

    static boolean is(List<Path> files) {
        return files.stream().anyMatch(f -> ends(f, ".bbmodel") || ends(f, ".json"));
    }

    private static boolean ends(Path f, String ending) {
        return f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(ending);
    }

    /** The message of the exception is a translation key. */
    static ModelPick read(List<Path> files) throws IOException {
        for (Path f : files) if (ends(f, ".bbmodel")) return project(f);
        JsonObject geo = null, moves = null;
        String name = "model";
        byte[] png = null;
        for (Path f : files) {
            if (ends(f, ".png")) png = bytes(f);
            if (!ends(f, ".json")) continue;
            JsonObject o = json(f);
            if (GeoFiles.isGeo(o)) {
                geo = o;
                name = name(f);
            } else if (!GeoFiles.moves(o).isEmpty()) moves = BbModel.named(o);
        }
        if (geo == null) throw new IOException("mce.editor.model.bad");
        if (png == null) throw new IOException("mce.editor.model.no_picture");
        JsonObject none = BbModel.named(new JsonObject());
        return checked(new ModelPick(name, geo, moves != null ? moves : none, png, 0));
    }

    private static ModelPick project(Path file) throws IOException {
        BbModel.Made made = BbModel.read(json(file));
        byte[] png = picture(made);
        return checked(new ModelPick(name(file), made.geo(), made.moves(), png, made.left()));
    }

    private static ModelPick checked(ModelPick p) throws IOException {
        if (p.png.length > AssetPayloads.MAX_SENT) throw new IOException("mce.editor.model.heavy");
        return p;
    }

    private static String name(Path file) {
        String called = file.getFileName().toString().replaceAll("(?i)(\\.geo)?\\.[^.]*$", "");
        String id = NewVariable.id(called, "story");
        String name = id == null ? "model" : id.substring(id.indexOf(':') + 1);
        return name.length() > 40 ? name.substring(0, 40) : name;
    }

    private static byte[] bytes(Path file) throws IOException {
        if (!Files.isRegularFile(file)) throw new IOException("mce.editor.model.bad");
        if (Files.size(file) > LARGEST_FILE) throw new IOException("mce.editor.model.heavy");
        return Files.readAllBytes(file);
    }

    private static JsonObject json(Path file) throws IOException {
        try {
            return JsonParser.parseString(new String(bytes(file), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException("mce.editor.model.bad", e);
        }
    }

    /** All pictures of a project in one, each as fine as it was. */
    private static byte[] picture(BbModel.Made made) throws IOException {
        NativeImage[] all = new NativeImage[made.sheets().size()];
        try {
            int fine = 1;
            for (int i = 0; i < all.length; i++) {
                BbModel.Sheet s = made.sheets().get(i);
                all[i] = NativeImage.read(s.png());
                fine = Math.max(fine, (int) Math.ceil(all[i].getWidth() / s.width()));
            }
            int w = (int) Math.round(made.width() * fine), h = (int) Math.round(made.height() * fine);
            if (all.length == 1 && all[0].getWidth() == w && all[0].getHeight() == h)
                return made.sheets().get(0).png();
            if (w > WIDEST || h > WIDEST) throw new IOException("mce.editor.model.heavy");
            try (NativeImage out = new NativeImage(w, h, true)) {
                for (int i = 0; i < all.length; i++) put(all[i], made.sheets().get(i), fine, out);
                return out.asByteArray();
            }
        } catch (IOException e) {
            throw e.getMessage() != null && e.getMessage().startsWith("mce.")
                    ? e
                    : new IOException("mce.editor.model.bad", e);
        } finally {
            for (NativeImage i : all) if (i != null) i.close();
        }
    }

    /** A picture that is taller than its model says is a moving one: the first of its frames is taken. */
    private static void put(NativeImage from, BbModel.Sheet s, int fine, NativeImage to) {
        double pixel = from.getWidth() / s.width() / fine;
        int top = (int) Math.round(s.top() * fine);
        int w = (int) Math.round(s.width() * fine), h = (int) Math.round(s.height() * fine);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int fx = (int) (x * pixel), fy = (int) (y * pixel);
                if (fx < from.getWidth() && fy < from.getHeight() && top + y < to.getHeight())
                    to.setPixelRGBA(x, top + y, from.getPixelRGBA(fx, fy));
            }
    }
}
