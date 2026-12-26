package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.pack.McePack;
import dev.mce.data.pack.StoryWriter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** Stories as files, for the window of the editor (D203): what lies there, one more, one put into this world. */
final class PackFiles {
    private PackFiles() {}

    /**
     * @param what nothing: only looks; {@code save}: {@code id} is a story and its version, with a blank between;
     *     {@code load}: {@code id} is a file
     */
    static JsonObject answer(AuthoringService authoring, ServerPlayer p, String what, String id) {
        JsonObject out = new JsonObject();
        try {
            if (what.equals("save")) {
                String[] of = id.split(" ", 2);
                boolean any = Files.isDirectory(AuthoringService.project(p.server, of[0]))
                        || !StoryWriter.write(MceServices.get().stories().current(), of[0]).isEmpty();
                out.addProperty(
                        "said",
                        any
                                ? "mce.editor.packs.saved:"
                                        + authoring.export(p.server, of[0], of[1]).getFileName()
                                : "mce.editor.packs.nothing");
            } else if (what.equals("load")) {
                McePack.Contents in = authoring.importPack(p.server, id);
                out.addProperty("said", "mce.editor.packs.loaded:" + in.manifest().namespace());
            }
        } catch (IOException | RuntimeException e) {
            out.addProperty("said", "mce.editor.error:" + e.getMessage());
        }
        JsonArray files = new JsonArray();
        List<Path> all = new ArrayList<>();
        try {
            for (String name : authoring.packs()) authoring.find(name).ifPresent(all::add);
        } catch (IOException e) {
            out.addProperty("said", "mce.editor.error:" + e.getMessage());
        }
        all.sort(Comparator.comparingLong(PackFiles::time).reversed());
        for (Path f : all) files.add(one(p, f));
        out.add("files", files);
        return out;
    }

    private static long time(Path f) {
        try {
            return Files.getLastModifiedTime(f).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private static JsonObject one(ServerPlayer p, Path f) {
        JsonObject o = new JsonObject();
        o.addProperty("file", f.getFileName().toString());
        o.addProperty("time", time(f));
        try (InputStream in = Files.newInputStream(f)) {
            McePack.Contents c = McePack.read(in);
            String ns = c.manifest().namespace();
            o.addProperty("story", ns);
            o.addProperty("version", c.manifest().version());
            o.addProperty("count", c.files().size());
            o.addProperty("here", Files.isDirectory(AuthoringService.project(p.server, ns)));
        } catch (IOException | RuntimeException e) {
            o.addProperty("broken", true);
        }
        return o;
    }
}
