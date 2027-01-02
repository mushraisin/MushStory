package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** What is just put in asks the author only for what it cannot do without (D215). */
class DemandTest {
    private static final Set<String> CHOSEN = Set.of("npc", "quest", "scene", "dialogue", "note");
    /** Pieces that are there to show exactly this. */
    private static final Set<String> MEANT = Set.of(
            "effect_npc", "together", "act", "photo", "heroes", "hero_as", "glass_guest", "glass_other", "lens_hidden",
            "chat", "chat_secret", "chat_join", "chat_walk", "chat_trade", "chat_quarrel", "device", "device_phone", "device_mirror",
            "glass_reaches", "tape_past", "dolls", "dolls_near", "call", "call_radio", "call_mirror", "skip", "dress", "dress_off");

    private static boolean reads(JsonObject o) {
        String json = o.toString()
                .replace("\"@anchor\"", "\"here\"")
                .replaceAll("(\"(?:text|title|name|say|ask|label|role)\":)\"@[^\"]+\"", "$1\"mce.story.gt.x\"")
                .replaceAll("\"@[^\"]+\"", "\"gt:x\"");
        return Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).result().isPresent();
    }

    /** Takes away each part that waits for a choice, and looks whether the rest still works. */
    private static void look(Piece p, JsonObject root, JsonElement at, String path, List<String> out) {
        if (at instanceof JsonArray all)
            for (int i = 0; i < all.size(); i++) look(p, root, all.get(i), path + "[]", out);
        if (!(at instanceof JsonObject o)) return;
        for (String k : List.copyOf(o.keySet())) {
            JsonElement was = o.get(k);
            boolean asks = CHOSEN.stream().anyMatch(c -> was.toString().contains("\"@" + c + "\""));
            if (!asks) continue;
            o.remove(k);
            if (reads(root)) out.add(p.label() + " " + path + k);
            o.add(k, was);
            look(p, root, was, path + k + ".", out);
        }
    }

    @Test
    void nothingNeedlessIsAskedFor() {
        List<String> out = new ArrayList<>();
        for (Piece p : ActionPieces.ACTIONS) {
            JsonObject o = JsonParser.parseString(p.json()).getAsJsonObject();
            if (!MEANT.contains(p.label()) && reads(o)) look(p, o, o, "", out);
        }
        assertEquals("", String.join("\n", out));
    }
}
