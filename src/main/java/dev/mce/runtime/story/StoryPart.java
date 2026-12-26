package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Something that goes on for a player for a while and is saved with the story: a fight, a chase. */
public interface StoryPart {
    void tick(MinecraftServer server);

    /** One story begins anew for a player. */
    void forget(ServerPlayer p, String story);

    void clear();

    /** Whether there is something new to save since the last time. */
    boolean takeDirty();

    JsonArray save();

    void load(JsonArray from);
}
