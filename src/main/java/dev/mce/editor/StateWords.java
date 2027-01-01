package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** What the state of the story says about a character or an event, in words. */
final class StateWords {
    private StateWords() {}

    /** What a character does and how far it is. */
    static String does(JsonObject o, String now) {
        String say = "mce.editor.state.people.", out = I18n.get(say + now);
        if (o.has("step")) out += " " + o.get("step").getAsString();
        if (o.has("stuck")) out += ", " + I18n.get(say + "stuck");
        if (!o.has("far")) return out;
        int far = o.get("far").getAsInt();
        return out + ", " + (far < 0 ? I18n.get(say + "elsewhere") : I18n.get(say + "far", far));
    }

    /** What an event still waits for, so that the author sees why nothing happens. */
    static String waits(JsonObject o, EditorSession session) {
        if (!o.has("why")) return "";
        String say = "mce.editor.state.why.", why = o.get("why").getAsString();
        List<String> out = new ArrayList<>();
        if (why.equals("if"))
            for (JsonElement e : o.getAsJsonArray("not")) out.add(Conditions.say(e, session.known::called));
        String told = why.equals("if")
                ? I18n.get(say + "if", String.join("; ", out))
                : why.equals("waits")
                        ? I18n.get(say + "waits", EditorText.value("when", o.get("when").getAsString()))
                        : I18n.get(say + why);
        if (o.has("count")) told += " " + o.get("count").getAsString();
        return o.has("far") ? told + ", " + I18n.get(say + "far", o.get("far").getAsInt()) : told;
    }
}
