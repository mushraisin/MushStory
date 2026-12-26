package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.data.model.Figure;
import dev.mce.data.model.Gender;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** A character made right where one is needed: a name is enough, all the rest can be changed later (D150). */
final class Newcomer {
    private Newcomer() {}

    /** While a name is typed, the last line of the list offers to make whoever is not there yet. */
    static void offer(SuggestBox box) {
        box.make(typed -> new Suggest.Option(FormEdit.NEW + typed.strip(), I18n.get("mce.editor.new_person", typed.strip())));
    }

    /** Whom a line of the list means; the offer makes them. */
    static String take(EditorSession session, String ns, String value) {
        return value.startsWith(FormEdit.NEW) ? make(session, ns, value.substring(FormEdit.NEW.length())) : value;
    }

    /** A skin of the mod for a man or a woman; not that of the author, who stands beside them. */
    static void dress(JsonObject model, Gender g, String name, EditorSession session) {
        var me = Minecraft.getInstance().player;
        String mine = me == null ? "" : me.getSkin().texture().getPath();
        List<String> left = (g == Gender.FEMALE ? OurSkins.WOMEN : OurSkins.MEN)
                .stream().filter(s -> !s.endsWith(mine)).toList();
        String skin = left.get(Math.floorMod(name.hashCode() + session.known.of("npc").size(), left.size()));
        model.addProperty("skin", skin);
        if (SkinsScreen.slim(skin)) model.addProperty("slim", true);
        else model.remove("slim");
    }

    /** What somebody new looks like at first: a woman for names like Olya. It is asked and easy to change. */
    static void begin(DocTree npc, String name, EditorSession session) {
        Gender g = name.strip().matches(".*[аяa]") ? Gender.FEMALE : Gender.MALE;
        npc.doc.addProperty("gender", g.id);
        JsonObject model = npc.doc.getAsJsonObject("model");
        dress(model, g, name, session);
        if (g == Gender.FEMALE) model.addProperty("bust", Figure.SMALL.id);
    }

    static String make(EditorSession session, String ns, String name) {
        String base = NewVariable.id(name.replace(":", " "), ns);
        if (base == null) base = ns + ":character";
        String id = base;
        for (int n = 2; session.known.has("npc", id); n++) id = base + "_" + n;
        DocTree npc = Templates.fresh("npc", id);
        begin(npc, name, session);
        npc.call(name);
        session.add(npc, name);
        PersonScreen.ask(session, npc, false, () -> session.again(npc));
        return id;
    }
}
