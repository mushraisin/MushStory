package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.data.model.Cue;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Enums;
import dev.mce.editor.TalkFlow.Laid;

/** Beside the page of a talk: whoever says or does what is picked, doing it (D150). */
final class TalkFigure {
    final WhoDoll doll = new WhoDoll();
    /** The face is looked at, not the whole body. */
    private boolean close;

    TalkFigure() {
        doll.figure.view(200, 8, 1.3f);
    }

    /** The first change of clothes that is done here, or null. */
    private static JsonObject dress(JsonObject cue) {
        for (var a : DialogueGraph.list(cue, "do"))
            if (a instanceof JsonObject o && DialogueGraph.text(o, "type").equals("dress") && o.get("model") instanceof JsonObject) return o;
        return null;
    }

    /** Who is shown at the right: whoever does what is hand.picked, or speaks. */
    String somebody(Laid l, int act) {
        if (l == null || !l.acts()) return null;
        JsonObject cue = act < 0 ? null : DialogueGraph.list(l.node(), "acts").get(act).getAsJsonObject();
        JsonObject dress = cue == null ? null : dress(cue);
        doll.wears(dress == null || Suggest.text(dress.getAsJsonObject("model"), "skin").isEmpty() ? null : dress.getAsJsonObject("model"));
        if (dress != null) {
            String who = dress.has("npc") ? DialogueGraph.text(dress, "npc") : Cue.PLAYER;
            doll.of(TalkCast.player(who) ? "me" : who);
            doll.mood(Enums.Mood.NEUTRAL);
            doll.play(null);
            return who;
        }
        if (cue != null && !TalkWords.body(cue)) return null;
        String who = cue != null && cue.has("who") ? DialogueGraph.text(cue, "who") : DialogueGraph.text(l.node(), "speaker");
        if (cue == null && l.mime()) return null;
        if (who.isEmpty()) return null;
        doll.of(TalkCast.player(who) ? "me" : who);
        JsonObject does = cue != null ? cue : l.node();
        String anim = DialogueGraph.text(does, "anim"), mood = DialogueGraph.text(does, "mood");
        if (anim.isEmpty() && cue != null && CuePieces.act(cue).matches("go|follow|leave")) anim = "mce:walk";
        doll.mood(Enums.Mood.CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(mood)).result().orElse(Enums.Mood.NEUTRAL));
        boolean near = cue != null && CuePieces.act(cue).equals("face");
        if (near != close) {
            doll.figure.face(near);
            if (!near) doll.figure.view(200, 8, 1.3f);
        }
        close = near;
        doll.play(anim.isEmpty() ? null : anim);
        return who;
    }
}
