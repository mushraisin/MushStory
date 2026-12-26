package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Reel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** One memory of a player (D107). Its picture is a small file of the world; the client takes it and sends it in parts. */
public final class MomentRun extends OwnRun<Reel.Moment> {
    private static final int LARGEST = 120_000, MOST = 12;

    /** Ticks the player has played since then, and whether it cannot be used any more. */
    int lived;

    boolean spent;
    private boolean asks = true;
    private long when = System.currentTimeMillis();
    private String file = "";
    private final StringBuilder parts = new StringBuilder();

    MomentRun(Reel.Moment what) {
        super(what);
    }

    /** Remembers something by itself: a chapter that begins, a quest that is done. */
    public static void keep(ServerPlayer p, String text, int after, String where) {
        MceServices.get()
                .progress()
                .own(p, new Reel.Moment(text, Optional.empty(), after, Optional.empty(), Optional.empty()), where);
    }

    @Override
    protected void after(OwnRun<Reel.Moment> was) {
        if (was instanceof MomentRun m) file = m.file;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("take", asks && what.picture().isEmpty());
        o.addProperty("fresh", asks);
        asks = false;
        return true;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (!o.has("part") || what.picture().isPresent()) return;
        parts.append(o.get("part").getAsString());
        if (parts.length() > LARGEST) parts.setLength(0);
        if (!o.has("last")) return;
        try {
            byte[] data = Base64.getDecoder().decode(parts.toString());
            if (file.isEmpty()) file = p.getUUID() + "/" + Long.toString(System.nanoTime(), 36) + ".png";
            Path to = folder(p.server).resolve(file);
            Files.createDirectories(to.getParent());
            Files.write(to, data);
        } catch (IOException | IllegalArgumentException e) {
            file = "";
        }
        parts.setLength(0);
    }

    /** Forgotten, or taken anew. */
    @Override
    protected void end(ServerPlayer p) {
        try {
            if (!file.isEmpty()) Files.deleteIfExists(folder(p.server).resolve(file));
        } catch (IOException e) {
            // a small file is left
        }
    }

    private static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("mce/moments");
    }

    /** What the client shows of it. */
    JsonObject told(MinecraftServer server) {
        JsonObject o = new JsonObject();
        o.addProperty("text", what.text());
        what.picture().map(ResourceLocation::toString).ifPresent(s -> o.addProperty("picture", s));
        try {
            Path at = folder(server).resolve(file);
            if (!file.isEmpty() && Files.exists(at))
                o.addProperty("data", Base64.getEncoder().encodeToString(Files.readAllBytes(at)));
        } catch (IOException e) {
            // it is shown without a picture
        }
        return o;
    }

    /** The newest memories of a player, the oldest of them first. */
    static List<JsonObject> newest(ServerPlayer p, int many) {
        List<MomentRun> all = of(p.getUUID());
        return all.subList(Math.max(0, all.size() - many), all.size()).stream()
                .map(m -> m.told(p.server))
                .toList();
    }

    static List<MomentRun> of(UUID who) {
        List<MomentRun> all = new ArrayList<>();
        MceServices.get().progress().own("moment").each(who, r -> all.add((MomentRun) r));
        all.sort(java.util.Comparator.comparingLong(m -> m.when));
        return all;
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("when", when);
        o.addProperty("file", file);
        o.addProperty("lived", lived);
        o.addProperty("spent", spent);
    }

    @Override
    protected void load(JsonObject o) {
        asks = false;
        when = o.get("when").getAsLong();
        file = o.get("file").getAsString();
        lived = o.has("lived") ? o.get("lived").getAsInt() : 0;
        spent = o.has("spent") && o.get("spent").getAsBoolean();
    }
}
