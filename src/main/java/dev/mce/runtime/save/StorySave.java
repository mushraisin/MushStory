package dev.mce.runtime.save;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.MceServices;
import dev.mce.runtime.dialogue.PickedAnswers;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.quest.QuestService;
import dev.mce.runtime.story.NoteBook;
import dev.mce.runtime.story.StoryOpen;
import dev.mce.runtime.story.StoryProgress;
import dev.mce.runtime.trigger.TriggerService;
import dev.mce.runtime.variables.VariableStore;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Story progress of a world (D13): world/player/quest variables, quests, fired triggers and
 * introductions, in one SavedData ({@code data/mce_story.dat}). Each part is a JSON string, so
 * the format follows the story data and stays readable in NBT tools. Loaded when the server has
 * started, marked dirty once a second when something changed, written with the world.
 */
public final class StorySave extends SavedData {
    /** Letters that surely fit, whatever they are. */
    static final int SHORT = 65535 / 3;

    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Save");
    static final String NAME = "mce_story";

    private final VariableStore variables;
    private final QuestService quests;
    private final TriggerService triggers;
    private final Acquaintances acquaintances;
    private final PickedAnswers picked;
    private final NoteBook notes;
    private final StoryProgress progress;
    private StorySave current;
    private Path dataDir;

    public StorySave(
            VariableStore variables,
            QuestService quests,
            TriggerService triggers,
            Acquaintances acquaintances,
            PickedAnswers picked,
            NoteBook notes,
            StoryProgress progress) {
        this.variables = variables;
        this.quests = quests;
        this.triggers = triggers;
        this.acquaintances = acquaintances;
        this.picked = picked;
        this.notes = notes;
        this.progress = progress;
    }

    private StorySave fresh() {
        return new StorySave(variables, quests, triggers, acquaintances, picked, notes, progress);
    }

    private StorySave read(CompoundTag tag, HolderLookup.Provider registries) {
        StorySave s = fresh();
        s.dataDir = dataDir;
        CompoundTag data = tag;
        boolean intact = true;
        try {
            data = SaveMigrator.standard().migrate(tag);
        } catch (RuntimeException e) {
            LOGGER.error("Story progress has an unsupported version", e);
            intact = false;
        }
        // each part on its own: one broken part must not cost the player the others
        intact &= part(data, "variables", variables::load);
        intact &= part(data, "quests", quests::load);
        intact &= part(data, "triggers", triggers::load);
        intact &= part(data, "acquaintances", acquaintances::load);
        intact &= part(data, "picked", picked::load);
        intact &= part(data, "notes", notes::load);
        intact &= part(data, "progress", progress::load);
        intact &= part(data, "open", StoryOpen::load);
        // the next world save overwrites the file, so keep what could not be read or was converted
        if (!intact || data != tag) backup(tag);
        return s;
    }

    private static boolean part(CompoundTag tag, String key, java.util.function.Consumer<JsonObject> load) {
        try {
            load.accept(json(tag, key));
            return true;
        } catch (RuntimeException e) {
            LOGGER.error("Story progress part '{}' could not be read completely", key, e);
            return false;
        }
    }

    private void backup(CompoundTag tag) {
        if (dataDir == null) return;
        Path file = dataDir.resolve(NAME + "_backup_" + System.currentTimeMillis() + ".dat");
        try {
            NbtIo.writeCompressed(tag, file);
            LOGGER.warn("The old story progress was kept in {}", file);
        } catch (IOException e) {
            LOGGER.error("Could not back up story progress to {}", file, e);
        }
    }

    static JsonObject json(CompoundTag tag, String key) {
        if (!tag.contains(key)) return new JsonObject();
        String text = tag.contains(key, Tag.TAG_BYTE_ARRAY)
                ? ScenePayloads.gunzip(tag.getByteArray(key))
                : tag.getString(key);
        return JsonParser.parseString(text).getAsJsonObject();
    }

    /** A text of the game holds 65535 bytes at most; a long story has more (D90). */
    static void put(CompoundTag tag, String key, JsonObject part) {
        String text = part.toString();
        if (text.length() < SHORT) tag.putString(key, text);
        else tag.putByteArray(key, ScenePayloads.gzip(text));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(SaveMigrator.KEY, SaveMigrator.VERSION);
        put(tag, "variables", variables.save());
        put(tag, "quests", quests.save());
        put(tag, "triggers", triggers.save());
        put(tag, "acquaintances", acquaintances.save());
        put(tag, "picked", picked.save());
        put(tag, "notes", notes.save());
        put(tag, "progress", progress.save());
        put(tag, "open", StoryOpen.save());
        return tag;
    }

    /** How far all stories are now, see {@link Kept}. */
    static JsonObject now(MceServices mce) {
        JsonObject o = new JsonObject();
        o.add("variables", mce.variables().save());
        o.add("quests", mce.quests().save());
        o.add("triggers", mce.triggers().save());
        o.add("acquaintances", mce.npcs().acquaintances().save());
        o.add("picked", mce.dialogues().picked().save());
        o.add("notes", mce.notes().save());
        o.add("progress", mce.progress().save());
        return o;
    }

    static void back(MceServices mce, MinecraftServer server, JsonObject to) {
        mce.variables().load(to.getAsJsonObject("variables"));
        mce.quests().load(to.getAsJsonObject("quests"));
        mce.triggers().back(to.getAsJsonObject("triggers"));
        mce.npcs().acquaintances().load(to.getAsJsonObject("acquaintances"));
        mce.dialogues().picked().load(to.getAsJsonObject("picked"));
        mce.notes().load(to.getAsJsonObject("notes"));
        mce.progress().back(server, to.getAsJsonObject("progress"));
    }

    /** Everything may be another one for this player. */
    static void tell(MceServices mce, ServerPlayer p) {
        mce.quests().sendJournal(p);
        mce.notes().onLogin(p);
        mce.npcs().sendTable(p);
    }

    /** Loads the world's story state into the services (called once per server start). */
    public void onServerStarted(ServerStartedEvent event) {
        attach(event.getServer());
    }

    public StorySave attach(MinecraftServer server) {
        dataDir = server.getWorldPath(LevelResource.ROOT).resolve("data");
        current = server.overworld()
                .getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(this::fresh, this::read), NAME);
        return current;
    }

    public void onServerTick(ServerTickEvent.Post event) {
        if (current == null || event.getServer().getTickCount() % 20 != 0) return;
        boolean changed = quests.takeDirty()
                | triggers.takeDirty()
                | acquaintances.takeDirty()
                | picked.takeDirty()
                | notes.takeDirty()
                | progress.takeDirty();
        for (var scope : dev.mce.data.model.VariableDecl.Scope.values()) changed |= variables.isDirty(scope);
        variables.clearDirty();
        if (changed) current.setDirty();
    }

    /** The world is saved right after this: make sure the last second of changes is in it. */
    public void onServerStopping() {
        StoryOpen.stopping(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer());
        if (current != null) current.setDirty();
    }

    public void onServerStopped() {
        StoryOpen.clear();
        current = null;
        quests.clear();
        triggers.clear();
        notes.clear();
        progress.clear();
    }
}
