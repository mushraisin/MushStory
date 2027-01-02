package dev.mce.runtime.save;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.runtime.scene.AnchorStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.LoggerFactory;

/**
 * A copy of a world in which its author plays like somebody who has just got the game (D290). What happens there is
 * forgotten with it; only the documents of the stories and the places of scenes are those of the real world.
 */
public final class TrialWorld {
    public static final String FILE = "trial.json";

    private TrialWorld() {}

    /** Turns a copied world that is not open into a trial of another one. */
    public static void mark(Path world, String of) throws IOException {
        JsonObject o = new JsonObject();
        o.addProperty("of", of);
        Files.createDirectories(world.resolve("mce"));
        Files.writeString(world.resolve("mce").resolve(FILE), o.toString());
    }

    /** The world this one is a trial of, as long as it is there. */
    public static Optional<Path> of(Path world) {
        Path file = world.resolve("mce").resolve(FILE);
        if (!Files.isRegularFile(file)) return Optional.empty();
        try {
            String name = JsonParser.parseString(Files.readString(file)).getAsJsonObject().get("of").getAsString();
            Path real = world.resolveSibling(name).normalize();
            return Files.isRegularFile(real.resolve("level.dat")) && !real.equals(world) ? Optional.of(real) : Optional.empty();
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    public static Optional<Path> of(MinecraftServer server) {
        return of(server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize());
    }

    /** A place an author has just set is set in the real world as well, which is not open meanwhile. */
    public static void place(MinecraftServer server, String name) {
        Path real = of(server).orElse(null);
        AnchorStore.Anchor a = AnchorStore.get(server).all().get(name);
        if (real == null) return;
        Path file = real.resolve("data").resolve(AnchorStore.NAME + ".dat");
        try {
            CompoundTag all = Files.isRegularFile(file) ? NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()) : new CompoundTag();
            CompoundTag data = all.getCompound("data"), places = data.getCompound("anchors");
            if (a == null) places.remove(name);
            else places.put(name, a.write());
            data.put("anchors", places);
            all.put("data", data);
            Files.createDirectories(file.getParent());
            NbtIo.writeCompressed(all, file);
        } catch (IOException e) {
            LoggerFactory.getLogger("MCE/Save").error("The place {} stays in the trial only", name, e);
        }
    }
}
