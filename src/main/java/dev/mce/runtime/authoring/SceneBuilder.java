package dev.mce.runtime.authoring;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.data.validate.Issue;
import dev.mce.runtime.scene.AnchorStore;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.joml.Vector3f;

/**
 * Creator Mode for scenes (M7, D14): the player flies in spectator mode and records camera keys
 * where they stand, adds subtitles, undoes, previews and saves. The draft path is drawn with
 * particles only that player sees. Leaving (save, cancel, logout) restores the game mode.
 */
public final class SceneBuilder {
    public enum Result {
        OK,
        NO_DRAFT,
        LOCKED,
        BUSY,
        NOTHING
    }

    private static final DustParticleOptions PATH = new DustParticleOptions(new Vector3f(1f, 0.85f, 0.4f), 1.2f);

    private final Supplier<StoryRegistry> registry;
    private final AuthoringService authoring;
    private final Map<UUID, SceneDraft> drafts = new HashMap<>();

    public SceneBuilder(Supplier<StoryRegistry> registry, AuthoringService authoring) {
        this.registry = registry;
        this.authoring = authoring;
    }

    public boolean editing(ServerPlayer p) {
        return drafts.containsKey(p.getUUID());
    }

    /** Opens a draft for a new or existing scene; sets the anchor here if it is not set yet. */
    public Result begin(ServerPlayer p, ResourceLocation id, String anchorName) {
        if (editing(p)) return Result.BUSY;
        var lease = authoring
                .leases()
                .acquire(id.getNamespace(), p.getUUID(), p.getGameProfile().getName());
        if (lease.isPresent()) return Result.LOCKED;
        AnchorStore anchors = AnchorStore.get(p.server);
        Optional<SceneDef> existing =
                Optional.ofNullable(registry.get().scenes().get(id));
        String anchor = existing.flatMap(SceneDef::anchor).orElse(anchorName);
        AnchorStore.Anchor a = anchors.find(anchor).orElseGet(() -> {
            AnchorStore.Anchor here = new AnchorStore.Anchor(
                    p.level().dimension(),
                    p.getBlockX() + 0.5,
                    p.getY(),
                    p.getBlockZ() + 0.5,
                    Math.round(p.getYRot() / 90f) * 90f);
            anchors.put(anchor, here);
            return here;
        });
        JsonObject json = existing.map(s -> SceneDef.CODEC
                        .encodeStart(JsonOps.INSTANCE, s)
                        .getOrThrow()
                        .getAsJsonObject())
                .orElseGet(JsonObject::new);
        SceneDraft d = new SceneDraft(id, anchor, a.frame(), p.gameMode.getGameModeForPlayer(), json);
        drafts.put(p.getUUID(), d);
        p.setGameMode(GameType.SPECTATOR);
        return Result.OK;
    }

    /** Camera key where the player's eyes are; {@code gap} ticks after the last camera key. */
    public Result camera(ServerPlayer p, int gap, boolean cut) {
        SceneDraft d = drafts.get(p.getUUID());
        if (d == null) return Result.NO_DRAFT;
        d.checkpoint();
        int t = d.lastCameraTime() < 0 ? 0 : d.lastCameraTime() + gap;
        d.addCamera(t, p.getX(), p.getEyeY(), p.getZ(), p.getXRot(), p.getYRot(), cut, 70);
        return Result.OK;
    }

    /** Subtitle starting at the last camera key (or 0) for {@code ticks}. */
    public Result say(ServerPlayer p, int ticks, ResourceLocation speaker, String text) {
        SceneDraft d = drafts.get(p.getUUID());
        if (d == null) return Result.NO_DRAFT;
        d.checkpoint();
        d.addSubtitle(Math.max(0, d.lastCameraTime()), d.nextTextKey(), text, ticks, speaker);
        return Result.OK;
    }

    public Result removeLast(ServerPlayer p) {
        SceneDraft d = drafts.get(p.getUUID());
        if (d == null) return Result.NO_DRAFT;
        d.checkpoint();
        return d.removeLast() ? Result.OK : Result.NOTHING;
    }

    public Result undo(ServerPlayer p, boolean redo) {
        SceneDraft d = drafts.get(p.getUUID());
        if (d == null) return Result.NO_DRAFT;
        return (redo ? d.redo() : d.undo()) ? Result.OK : Result.NOTHING;
    }

    /** Validates and writes the scene (and new subtitle text) to the world workspace. */
    public List<Issue> save(ServerPlayer p) throws IOException {
        SceneDraft d = drafts.get(p.getUUID());
        if (d == null) return List.of();
        writeText(p.server, d, "en_us");
        String lang = p.clientInformation().language();
        if (!lang.equals("en_us")) writeText(p.server, d, lang);
        d.newText.clear();
        JsonObject file = new JsonObject();
        file.addProperty("schemaVersion", dev.mce.data.load.JsonMigrator.CURRENT.getOrDefault(FileKind.SCENE, 1));
        d.json.entrySet().forEach(e -> file.add(e.getKey(), e.getValue()));
        return authoring.save(p.server, d.id, FileKind.SCENE, file);
    }

    public Result leave(ServerPlayer p) {
        SceneDraft d = drafts.remove(p.getUUID());
        if (d == null) return Result.NO_DRAFT;
        p.setGameMode(d.previousMode);
        authoring.leases().release(d.id.getNamespace(), p.getUUID());
        return Result.OK;
    }

    public Optional<String> summary(ServerPlayer p) {
        SceneDraft d = drafts.get(p.getUUID());
        if (d == null) return Optional.empty();
        return Optional.of(d.id + ": " + d.count("camera") + " camera, " + d.count("subtitle") + " subtitle, "
                + d.json.get("duration").getAsInt() + " ticks, anchor " + d.anchor);
    }

    public Optional<ResourceLocation> draftId(ServerPlayer p) {
        return Optional.ofNullable(drafts.get(p.getUUID())).map(d -> d.id);
    }

    /** Draws camera keys and the path between them; renews the lease. */
    public void tick(MinecraftServer server) {
        if (drafts.isEmpty() || server.getTickCount() % 10 != 0) return;
        drafts.entrySet().removeIf(e -> server.getPlayerList().getPlayer(e.getKey()) == null);
        for (var e : drafts.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            SceneDraft d = e.getValue();
            if (server.getTickCount() % 600 == 0) {
                authoring
                        .leases()
                        .acquire(
                                d.id.getNamespace(),
                                p.getUUID(),
                                p.getGameProfile().getName());
            }
            V3 prev = null;
            for (JsonElement k : d.keys("camera")) {
                JsonObject key = k.getAsJsonObject();
                if (!key.has("pos")) continue;
                var pos = key.getAsJsonArray("pos");
                V3 w = d.frame.toWorld(new V3(
                        pos.get(0).getAsDouble(),
                        pos.get(1).getAsDouble(),
                        pos.get(2).getAsDouble()));
                p.serverLevel().sendParticles(p, ParticleTypes.END_ROD, true, w.x(), w.y(), w.z(), 1, 0, 0, 0, 0);
                if (prev != null) {
                    int steps = Math.max(4, (int)
                            (Math.sqrt(sq(w.x() - prev.x()) + sq(w.y() - prev.y()) + sq(w.z() - prev.z())) * 2));
                    for (int i = 1; i < steps; i++) {
                        double f = i / (double) steps;
                        p.serverLevel()
                                .sendParticles(
                                        p,
                                        PATH,
                                        true,
                                        prev.x() + (w.x() - prev.x()) * f,
                                        prev.y() + (w.y() - prev.y()) * f,
                                        prev.z() + (w.z() - prev.z()) * f,
                                        1,
                                        0,
                                        0,
                                        0,
                                        0);
                    }
                }
                prev = w;
            }
        }
    }

    private static double sq(double v) {
        return v * v;
    }

    /** Called when a player leaves: the draft is dropped (nothing was saved) and the mode restored. */
    public void onLogout(ServerPlayer p) {
        leave(p);
    }

    /** New subtitle text goes into en_us and the author's own language, so neither shows a key. */
    private void writeText(MinecraftServer server, SceneDraft d, String locale) throws IOException {
        authoring.writeText(server, d.id.getNamespace(), locale, d.newText);
    }
}
