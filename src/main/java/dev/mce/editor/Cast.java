package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.Cue;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Who takes part in a talk: who speaks, who is spoken to, who does something there (D150). */
final class Cast {
    private Cast() {}

    /** The line names somebody of the talk, or the player. */
    static boolean mine(DocTree tree, DocTree.Row r) {
        return tree.kind.equals("dialogue")
                && r.key() != null
                && r.path().matches(".*acts\\[\\d+]\\.(who|to)|nodes\\[\\d+]\\.(to|speaker)");
    }

    /** Whoever the player speaks to, in a talk that many share. */
    static final String THEM = dev.mce.data.model.DialogueNode.THEM.toString();

    /** The characters, in the order they come up. */
    static List<String> of(JsonObject doc) {
        Set<String> out = new LinkedHashSet<>();
        for (JsonElement e : DialogueGraph.list(doc, "participants")) out.add(e.getAsString());
        for (JsonElement e : DialogueGraph.list(doc, "nodes")) {
            JsonObject n = e.getAsJsonObject();
            for (String k : new String[] {"speaker", "to", "npc"}) add(out, n, k);
            for (JsonElement a : DialogueGraph.list(n, "acts")) {
                add(out, a.getAsJsonObject(), "who");
                add(out, a.getAsJsonObject(), "to");
            }
        }
        return List.copyOf(out);
    }

    private static void add(Set<String> to, JsonObject o, String key) {
        String id = DialogueGraph.text(o, key);
        if (id.contains(":")) to.add(id); // the player, away and down are nobody of the story
    }

    static List<Suggest.Option> options(DocTree tree, DocTree.Row r, Suggest.Known known) {
        List<Suggest.Option> out = new ArrayList<>(List.of(new Suggest.Option(Cue.PLAYER, ""), new Suggest.Option(THEM, TalkWords.them())));
        List<Suggest.Option> all = known.of("npc");
        List<String> here = of(tree.doc);
        for (String id : here)
            if (!id.equals(THEM)) out.add(all.stream()
                    .filter(o -> o.value().equals(id))
                    .findFirst()
                    .orElse(new Suggest.Option(id, "")));
        boolean look = r.key().equals("to")
                && r.parent().isJsonObject()
                && CuePieces.act(r.parent().getAsJsonObject()).equals("look");
        if (look) {
            out.add(new Suggest.Option(Cue.AWAY, ""));
            out.add(new Suggest.Option(Cue.DOWN, ""));
        }
        all.stream().filter(o -> !here.contains(o.value())).forEach(out::add);
        return out;
    }
}
