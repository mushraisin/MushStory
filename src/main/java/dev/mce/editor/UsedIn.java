package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;

/** An effect or a movement has been made: where it is to be seen now. A cutscene or an event with it is begun (D248). */
final class UsedIn {
    /** What is begun and what it holds; AT is the thing itself. */
    private record Way(String name, String kind, String when, String piece) {}

    private static final List<Way> EFFECT = List.of(
            new Way("scene", "scene", "", "{'type':'event','keys':[{'t':0,'action':'effect','effect':'AT','pos':[0,0,0]}]}"),
            new Way("enter", "trigger", "enter", "{'type':'effect','effect':'AT'}"),
            new Way("use", "trigger", "use", "{'type':'effect','effect':'AT'}"));
    private static final List<Way> MOVE = List.of(
            new Way("scene", "scene", "", "{'type':'anim','target':'player','keys':[{'t':0,'anim':'AT'}]}"),
            new Way("npc", "trigger", "enter", "{'type':'act','npc':'@npc','anim':'AT'}"),
            new Way("use", "trigger", "use", "{'type':'act','anim':'AT'}"));
    private static final int ROOM = 20, USUAL = 100;

    private UsedIn() {}

    static void offer(Screen from, EditorSession session, Saver saver, DocTree tree, SuggestBox box) {
        List<Way> all = tree.kind.equals("effect") ? EFFECT : MOVE;
        List<Suggest.Option> options = new ArrayList<>();
        for (Way w : all) options.add(new Suggest.Option(w.name, I18n.get("mce.editor.used." + tree.kind + "." + w.name)));
        box.near(from.width * 0.7, from.height);
        box.open(options, o -> {
            Way w = all.get(options.indexOf(o));
            Runnable go = () -> begin(from, session, tree, w);
            if (tree.dirty) saver.leave(go); // another document can only name what is there
            else go.run();
        });
    }

    private static void begin(Screen from, EditorSession session, DocTree of, Way w) {
        String name = session.known.fresh(w.kind, of.name()), id = of.id;
        for (int n = 2; session.known.has(w.kind, id); n++) id = of.id + "_" + n;
        DocTree made = Templates.fresh(w.kind, id);
        if (!w.when.isEmpty()) WhenScreen.put(made, w.when, "", session.known);
        JsonObject piece = Pieces.make(Piece.p(w.name, w.piece), made, session.known, null).getAsJsonObject();
        piece = JsonParser.parseString(piece.toString().replace("\"AT\"", "\"" + of.id + "\"")).getAsJsonObject();
        if (w.kind.equals("scene")) {
            made.doc.getAsJsonArray("tracks").add(piece);
            int ticks = of.kind.equals("effect") ? of.doc.has("ticks") ? of.doc.get("ticks").getAsInt() : 40 : PoseKeys.length(of.doc);
            made.doc.addProperty("duration", Math.max(USUAL, ticks + ROOM));
        } else {
            JsonArray does = new JsonArray();
            does.add(piece);
            made.doc.add("actions", does);
            made.begun = null;
        }
        made.call(name);
        SpotEdit.first(session, made, () -> Opened.show(from, session, made, Minecraft.getInstance().options.languageCode));
    }
}
