package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Hero;
import java.util.ArrayList;
import java.util.List;

/** Whom the player of {@link HeroesRun} may choose, and whether they may do it again afterwards. */
final class HeroOffer {
    final List<Integer> may = new ArrayList<>();
    boolean must;
    int until;
    /** Whom they may choose again and again, until the story ends it. */
    private final List<Integer> always = new ArrayList<>();

    private List<Action> each = List.of();

    boolean any() {
        return !may.isEmpty();
    }

    void set(Hero.Heroes to, List<Integer> who) {
        may.clear();
        always.clear();
        each = List.of();
        if (to.open() == Hero.Open.NEVER) {
            must = false;
            until = 0;
            return;
        }
        may.addAll(who);
        must = to.must();
        until = (int) (to.seconds() * 20);
        if (to.open() != Hero.Open.ALWAYS) return;
        always.addAll(who);
        each = to.then();
    }

    /** They have chosen, or it is too late. */
    void close() {
        may.clear();
        until = 0;
    }

    /** They stand there as somebody else. */
    void again() {
        if (always.isEmpty() || any()) return;
        may.addAll(always);
        must = false; // the first time was asked for by the story
    }

    /** What happens after each change. */
    List<Action> each() {
        return each;
    }

    /** @return true when the time is up now */
    boolean late() {
        if (!any() || until <= 0 || --until > 0) return false;
        close();
        return true;
    }

    JsonArray list() {
        return list(may);
    }

    private static JsonArray list(List<Integer> all) {
        JsonArray out = new JsonArray();
        all.forEach(out::add);
        return out;
    }

    void save(JsonObject o) {
        o.add("may", list());
        o.addProperty("must", must);
        o.addProperty("until", until);
        o.add("always", list(always));
        o.add("each", actions(each));
    }

    static JsonArray actions(List<Action> all) {
        JsonArray out = new JsonArray();
        for (Action a : all) Action.CODEC.encodeStart(JsonOps.INSTANCE, a).result().ifPresent(out::add);
        return out;
    }

    static List<Action> actions(JsonObject o, String field) {
        List<Action> out = new ArrayList<>();
        if (o.has(field))
            for (JsonElement e : o.getAsJsonArray(field))
                Action.CODEC.parse(JsonOps.INSTANCE, e).result().ifPresent(out::add);
        return List.copyOf(out);
    }

    void load(JsonObject o) {
        o.getAsJsonArray("may").forEach(i -> may.add(i.getAsInt()));
        must = o.get("must").getAsBoolean();
        until = o.get("until").getAsInt();
        if (o.has("always")) o.getAsJsonArray("always").forEach(i -> always.add(i.getAsInt()));
        each = actions(o, "each");
    }
}
