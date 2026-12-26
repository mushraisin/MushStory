package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** A character made right where one is needed: a name is enough, all the rest can be changed later (D150). */
final class Newcomer {
    /** So that several of them do not look the same. */
    private static final String[] SKINS = {
        "slim/noor", "wide/kai", "slim/zuri", "wide/efe", "slim/sunny", "wide/makena", "slim/ari", "wide/steve", "slim/alex"
    };

    private Newcomer() {}

    /** While a name is typed, the last line of the list offers to make whoever is not there yet. */
    static void offer(SuggestBox box) {
        box.make(typed -> new Suggest.Option(FormEdit.NEW + typed.strip(), I18n.get("mce.editor.new_person", typed.strip())));
    }

    /** Whom a line of the list means; the offer makes them. */
    static String take(EditorSession session, String ns, String value) {
        return value.startsWith(FormEdit.NEW) ? make(session, ns, value.substring(FormEdit.NEW.length())) : value;
    }

    /** Not that of the author, who stands beside them; the slim ones for names like Olya. It is easy to change. */
    private static String skin(String name, int n) {
        var me = Minecraft.getInstance().player;
        String mine = me == null ? "" : me.getSkin().texture().getPath();
        List<String> left = Stream.of(SKINS)
                .filter(s -> !mine.contains(s.substring(5)) && s.startsWith("slim") == name.strip().matches(".*[аяa]"))
                .toList();
        return left.get(n % left.size());
    }

    static String make(EditorSession session, String ns, String name) {
        String base = NewVariable.id(name.replace(":", " "), ns);
        if (base == null) base = ns + ":character";
        String id = base;
        for (int n = 2; session.known.has("npc", id); n++) id = base + "_" + n;
        DocTree npc = Templates.fresh("npc", id);
        String skin = skin(name, session.known.of("npc").size());
        JsonObject model = npc.doc.getAsJsonObject("model");
        model.addProperty("skin", "minecraft:textures/entity/player/" + skin + ".png");
        model.addProperty("slim", skin.startsWith("slim"));
        npc.call(name);
        session.add(npc, name);
        return id;
    }
}
