package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.world.phys.Vec3;

/**
 * Somebody who can be reached with a radio, a phone or a mirror (D105).
 *
 * @param index in the list of the story; -1: they call themselves
 * @param from where a radio is heard, or null: everywhere
 */
record FarContact(
        int index,
        String key,
        String called,
        String npc,
        String skin,
        double at,
        boolean talk,
        boolean talked,
        Vec3 from,
        double far) {

    static FarContact of(JsonObject o, UnaryOperator<String> text) {
        boolean calls = !o.has("i");
        return new FarContact(
                calls ? -1 : o.get("i").getAsInt(),
                o.get("key").getAsString(),
                text.apply(o.get("called").getAsString()),
                o.has("npc") ? o.get("npc").getAsString() : "",
                o.has("skin") ? o.get("skin").getAsString() : "",
                o.get("at").getAsDouble(),
                calls || o.get("talk").getAsBoolean(),
                !calls && o.get("talked").getAsBoolean(),
                o.has("from") && o.has("far") && !calls ? PlayView.vec(o.getAsJsonArray("from")) : null,
                o.has("far") ? o.get("far").getAsDouble() : 0);
    }

    boolean calls() {
        return index < 0;
    }

    /** How well a radio at this place hears them, 0 to 1. */
    double reach(Vec3 here) {
        if (from == null) return 1;
        return Math.clamp((1 - here.distanceTo(from) / far) * 2.2, 0, 1);
    }

    /** Something that was said. */
    record Said(String who, String text) {
        static List<Said> all(JsonObject log, String key, UnaryOperator<String> text) {
            List<Said> out = new ArrayList<>();
            if (!log.has(key)) return out;
            JsonArray a = log.getAsJsonArray(key);
            for (int i = 0; i + 1 < a.size(); i += 2)
                out.add(new Said(a.get(i).getAsString(), text.apply(a.get(i + 1).getAsString())));
            return out;
        }
    }
}
