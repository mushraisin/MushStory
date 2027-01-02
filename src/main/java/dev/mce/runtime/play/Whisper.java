package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Chat.Trace;
import dev.mce.data.model.Enums.Mood;
import dev.mce.runtime.anim.Speech;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.npc.NpcEntity;
import java.util.List;

/** A line one character says to another, heard by who is near enough (D122). */
public final class Whisper {
    private Whisper() {}

    /** As long as it is read in the longest language of the story. */
    static int reads(String key) {
        int most = 0;
        for (var table : MceServices.get().stories().current().lang().values())
            most = Math.max(most, Speech.reads(table.getOrDefault(key, "")));
        return Math.max(most, 30);
    }

    static String usual(Mood mood) {
        if (mood == Mood.ANGRY) return "mce:angry";
        if (mood == Mood.SURPRISED) return "mce:surprised";
        if (mood == Mood.AFRAID) return "mce:worry";
        return "mce:talk";
    }

    /** @param text empty: nothing is understood of it @return how long it takes, in ticks */
    public static int say(NpcEntity n, String text, Mood mood, double hear, List<NpcEntity> cast) {
        int ticks = text.isEmpty() ? 40 : reads(text);
        JsonObject o = new JsonObject();
        o.addProperty("entity", n.getId());
        if (!text.isEmpty()) o.addProperty("say", text);
        o.addProperty("ticks", ticks);
        o.addProperty("hear", hear);
        o.addProperty("quiet", false);
        o.addProperty("trace", Trace.DUST.id);
        o.addProperty("mood", mood.id);
        o.addProperty("anim", usual(mood));
        o.add("cast", cast(cast));
        MceNetwork.near(n, new PlayPayloads.Told("chat", true, o.toString()));
        return ticks;
    }

    public static void hush(NpcEntity n, List<NpcEntity> cast) {
        JsonObject o = new JsonObject();
        o.addProperty("entity", n.getId());
        o.add("cast", cast(cast));
        MceNetwork.near(n, new PlayPayloads.Told("chat", false, o.toString()));
    }

    /** Only these fall silent when one of them speaks: others go on beside them. */
    static JsonArray cast(List<NpcEntity> all) {
        JsonArray out = new JsonArray();
        all.forEach(n -> out.add(n.getId()));
        return out;
    }
}
