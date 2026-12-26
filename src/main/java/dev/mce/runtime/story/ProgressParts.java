package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;

/** What {@link StoryProgress} is made of: every thing is saved, read and taken back to another moment on its own. */
final class ProgressParts {
    /** A player is told {@code off} and {@code on} when it becomes another one. */
    private record Part(
            Supplier<JsonElement> save,
            Consumer<JsonElement> load,
            Runnable clear,
            Consumer<ServerPlayer> off,
            Consumer<ServerPlayer> on) {}

    private static final Consumer<ServerPlayer> NOTHING = p -> {};

    private final Map<String, Part> all = new LinkedHashMap<>();
    private String last;

    ProgressParts list(String name, Supplier<JsonArray> save, Consumer<JsonArray> load, Runnable clear) {
        return add(name, new Part(save::get, o -> load.accept(o.getAsJsonArray()), clear, NOTHING, NOTHING));
    }

    ProgressParts map(String name, Supplier<JsonObject> save, Consumer<JsonObject> load, Runnable clear) {
        return add(name, new Part(save::get, o -> load.accept(o.getAsJsonObject()), clear, NOTHING, NOTHING));
    }

    private ProgressParts add(String name, Part p) {
        all.put(name, p);
        last = name;
        return this;
    }

    /** How a player hears that the one added last is another one now. */
    void told(Consumer<ServerPlayer> off, Consumer<ServerPlayer> on) {
        Part p = all.get(last);
        all.put(last, new Part(p.save, p.load, p.clear, off, on));
    }

    void told(Consumer<ServerPlayer> on) {
        told(NOTHING, on);
    }

    void clear() {
        all.values().forEach(x -> x.clear.run());
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        all.forEach((name, x) -> o.add(name, x.save.get()));
        return o;
    }

    void load(JsonObject from) {
        all.forEach((name, x) -> {
            if (from.has(name)) x.load.accept(from.get(name));
        });
    }

    /** What is the same then and now goes on as it is. @param own takes a part back in its own way, or says no */
    void back(List<ServerPlayer> players, JsonObject to, BiPredicate<String, JsonElement> own) {
        all.forEach((name, x) -> {
            JsonElement then = to.get(name);
            if (then == null || then.equals(x.save.get())) return;
            players.forEach(x.off);
            if (!own.test(name, then)) {
                x.clear.run();
                x.load.accept(then);
            }
            players.forEach(x.on);
        });
    }
}
