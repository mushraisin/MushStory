package dev.mce.runtime.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Progress of one quest for one owner (a player, or the world for shared quests). */
public final class QuestProgress {
    public enum Status {
        NOT_STARTED("not_started"),
        ACTIVE("active"),
        COMPLETED("completed"),
        FAILED("failed");

        public final String id;

        Status(String id) {
            this.id = id;
        }

        static Status of(String id) {
            for (Status s : values()) if (s.id.equals(id)) return s;
            return NOT_STARTED;
        }
    }

    Status status = Status.NOT_STARTED;
    final Set<String> done = new LinkedHashSet<>();
    final Map<String, Integer> counts = new HashMap<>();
    /** Where the quest started (origin of anchor-less reach objectives). */
    double ox, oy, oz;

    public Status status() {
        return status;
    }

    public boolean done(String objective) {
        return done.contains(objective);
    }

    public int count(String objective) {
        return counts.getOrDefault(objective, 0);
    }

    JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("status", status.id);
        JsonArray d = new JsonArray();
        done.forEach(d::add);
        o.add("done", d);
        JsonObject c = new JsonObject();
        counts.forEach(c::addProperty);
        o.add("counts", c);
        JsonArray origin = new JsonArray();
        origin.add(ox);
        origin.add(oy);
        origin.add(oz);
        o.add("origin", origin);
        return o;
    }

    static QuestProgress fromJson(JsonObject o) {
        QuestProgress p = new QuestProgress();
        p.status = Status.of(o.has("status") ? o.get("status").getAsString() : "");
        if (o.has("done")) o.getAsJsonArray("done").forEach(e -> p.done.add(e.getAsString()));
        if (o.has("counts"))
            o.getAsJsonObject("counts")
                    .entrySet()
                    .forEach(e -> p.counts.put(e.getKey(), e.getValue().getAsInt()));
        if (o.has("origin")) {
            JsonArray a = o.getAsJsonArray("origin");
            p.ox = a.get(0).getAsDouble();
            p.oy = a.get(1).getAsDouble();
            p.oz = a.get(2).getAsDouble();
        }
        return p;
    }
}
