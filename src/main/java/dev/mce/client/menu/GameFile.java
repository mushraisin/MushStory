package dev.mce.client.menu;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceMod;
import dev.mce.core.Ready;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/**
 * A whole game as one file (D208): the mods, the main menu with the look, and the world with its story. It is a
 * {@code .mrpack}, which launchers open as a game of its own.
 */
public final class GameFile {
    private static final Set<String> NOT_MODS = Set.of("minecraft", "neoforge");

    /**
     * @param mode how players begin; null leaves it as it is in the world
     * @param menu the main menu as it is now
     */
    public record Order(String name, String version, GameType mode, JsonObject menu, Path world, List<String> packs) {}

    /** @param button the menu has a button for a new game; else the world lies among the saved ones */
    public record Done(Path file, boolean mod, boolean button) {}

    private GameFile() {}

    public static Path file(String name, String version) {
        return FMLPaths.CONFIGDIR.get().resolve("mce").resolve("exported").resolve(folder(name) + "-" + version + ".mrpack");
    }

    /** What may stand in the name of a folder on every system. */
    static String folder(String name) {
        String s = name.replaceAll("[^\\p{L}\\p{N} _-]", "").strip();
        return s.isEmpty() ? "game" : s;
    }

    /** The menu begins this world. False when it has no button for that. */
    static boolean aim(JsonObject menu, String world) {
        boolean any = false;
        JsonArray parts = menu.has("parts") ? menu.getAsJsonArray("parts") : new JsonArray();
        for (JsonElement e : parts) {
            JsonObject p = e.getAsJsonObject();
            if (!p.has("do") || !p.get("do").getAsString().equals("new_game")) continue;
            p.addProperty("arg", world);
            any = true;
        }
        return any;
    }

    /** Takes a while: not on the thread of the picture. The world has to be saved before. */
    public static Done make(Order o) throws IOException {
        Path out = file(o.name(), o.version()), part = out.resolveSibling(out.getFileName() + ".part");
        Path room = Files.createTempDirectory("mce_game");
        Files.createDirectories(out.getParent());
        try {
            String world = folder(o.name());
            JsonObject menu = o.menu().deepCopy();
            boolean button = aim(menu, world);
            Worlds.clean(o.world(), room);
            begins(room.resolve("level.dat"), o);
            Map<String, Path> mods = mods();
            try (OutputStream s = Files.newOutputStream(part);
                    ZipOutputStream zip = new ZipOutputStream(s, StandardCharsets.UTF_8)) {
                text(zip, "modrinth.index.json", index(o));
                for (var m : mods.entrySet()) put(zip, "overrides/mods/" + m.getKey(), m.getValue());
                Path look = FMLPaths.CONFIGDIR.get().resolve("mce").resolve("look");
                all(zip, look, "overrides/config/mce/look/", Set.of(MenuDef.FILE));
                if (button || Files.isRegularFile(look.resolve(MenuDef.FILE)))
                    text(zip, "overrides/config/mce/look/" + MenuDef.FILE, menu);
                all(zip, room, (button ? "overrides/config/mce/worlds/" : "overrides/saves/") + world + "/", Set.of());
                packs(zip, o.packs());
            }
            Files.move(part, out, StandardCopyOption.REPLACE_EXISTING);
            return new Done(out, mods.containsValue(own()), button);
        } finally {
            Files.deleteIfExists(part);
            drop(room);
        }
    }

    private static JsonObject index(Order o) {
        JsonObject needs = new JsonObject(), i = new JsonObject();
        needs.addProperty("minecraft", SharedConstants.getCurrentVersion().getName());
        needs.addProperty("neoforge", version("neoforge"));
        i.addProperty("formatVersion", 1);
        i.addProperty("game", "minecraft");
        i.addProperty("versionId", o.version());
        i.addProperty("name", o.name());
        i.add("files", new JsonArray());
        i.add("dependencies", needs);
        return i;
    }

    private static String version(String mod) {
        return ModList.get().getModContainerById(mod).orElseThrow().getModInfo().getVersion().toString();
    }

    /** The file of this mod; started from its source it is none, then the build names the finished one. */
    private static Path own() {
        Path p = ModList.get().getModFileById(MceMod.MOD_ID).getFile().getFilePath();
        return Files.isRegularFile(p) ? p : Path.of(System.getProperty("mce.jar", ""));
    }

    /** The files of all mods that are on; those inside other mods come with them. */
    private static Map<String, Path> mods() {
        Map<String, Path> all = new LinkedHashMap<>();
        for (var f : ModList.get().getModFiles()) {
            Path p = f.getFile().getFilePath();
            String id = f.getMods().isEmpty() ? "" : f.getMods().getFirst().getModId();
            if (NOT_MODS.contains(id)) continue;
            if (id.equals(MceMod.MOD_ID)) p = own();
            else if (id.equals(Ready.MOD) && !Files.isRegularFile(p)) // started from its source: the one built with the mod
                p = own().resolveSibling(own().getFileName().toString().replace("mushstory-", "mushstory-mechanics-"));
            if (p.getFileSystem() == FileSystems.getDefault()
                    && Files.isRegularFile(p)
                    && p.toString().endsWith(".jar")) all.put(p.getFileName().toString(), p);
        }
        return all;
    }

    /** Players begin anew, in the mode of the game and without the rights of its author. */
    private static void begins(Path level, Order o) throws IOException {
        CompoundTag all = NbtIo.readCompressed(level, NbtAccounter.unlimitedHeap()), data = all.getCompound("Data");
        data.remove("Player");
        data.putString("LevelName", o.name());
        if (o.mode() != null) {
            data.putInt("GameType", o.mode().getId());
            data.putBoolean("allowCommands", false);
        }
        NbtIo.writeCompressed(all, level);
    }

    /** The resource packs that are on, and the line of the options that turns them on. */
    private static void packs(ZipOutputStream zip, List<String> ids) throws IOException {
        Path dir = Minecraft.getInstance().getResourcePackDirectory();
        List<String> on = new ArrayList<>(List.of("vanilla", "mod_resources"));
        for (String id : new LinkedHashSet<>(ids)) {
            if (!id.startsWith("file/")) continue;
            Path p = dir.resolve(id.substring(5));
            String to = "overrides/resourcepacks/" + id.substring(5);
            if (Files.isRegularFile(p)) put(zip, to, p);
            else if (Files.isDirectory(p)) all(zip, p, to + "/", Set.of());
            else continue;
            on.add(id);
        }
        if (on.size() == 2) return;
        zip.putNextEntry(new ZipEntry("overrides/options.txt"));
        zip.write(("resourcePacks:" + new Gson().toJson(on) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    private static void all(ZipOutputStream zip, Path dir, String to, Set<String> but) throws IOException {
        if (!Files.isDirectory(dir)) return;
        List<Path> files;
        try (Stream<Path> s = Files.walk(dir)) {
            files = s.filter(Files::isRegularFile)
                    .filter(p -> !p.toString().endsWith(".part"))
                    .toList();
        }
        for (Path p : files) {
            String at = dir.relativize(p).toString().replace('\\', '/');
            if (!but.contains(at)) put(zip, to + at, p);
        }
    }

    private static void put(ZipOutputStream zip, String to, Path from) throws IOException {
        zip.putNextEntry(new ZipEntry(to));
        Files.copy(from, zip);
        zip.closeEntry();
    }

    private static void text(ZipOutputStream zip, String to, JsonObject what) throws IOException {
        zip.putNextEntry(new ZipEntry(to));
        zip.write(what.toString().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void drop(Path dir) throws IOException {
        List<Path> all;
        try (Stream<Path> s = Files.walk(dir)) {
            all = s.sorted(java.util.Comparator.reverseOrder()).toList();
        }
        for (Path p : all) Files.deleteIfExists(p);
    }
}
