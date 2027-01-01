package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** Takes what was begun and never written out of a talk. */
final class TalkTidy {
    private final TalkHand on;

    TalkTidy(TalkHand on) {
        this.on = on;
    }

    /** Answers that nobody wrote and that lead nowhere of their own go too; one is always left. */
    private void answers() {
        for (int i = 0; i < on.graph.nodes().size(); i++) {
            JsonObject n = on.graph.node(i);
            if (!n.has("options")) continue;
            var all = n.getAsJsonArray("options");
            for (int k = all.size() - 1; k >= 0 && all.size() > 1; k--) {
                JsonObject o = all.get(k).getAsJsonObject();
                String words = on.write.words(DialogueGraph.text(o, "text"));
                if (!words.isBlank() && !words.equals("...") || o.has("actions") || !leadsAsOther(all, k)) continue;
                int at = k;
                on.change(() -> all.remove(at));
            }
        }
    }

    /** Whether what follows this answer follows another one as well, or it is the end. */
    private boolean leadsAsOther(JsonArray all, int k) {
        String to = DialogueGraph.text(all.get(k).getAsJsonObject(), "next");
        int at = on.graph.index(to);
        if (at < 0 || DialogueGraph.text(on.graph.node(at), "type").equals("end")) return true;
        for (int i = 0; i < all.size(); i++)
            if (i != k && DialogueGraph.text(all.get(i).getAsJsonObject(), "next").equals(to)) return true;
        return false;
    }

    /** Lines that were begun and never written go before the talk is saved; the last line there is stays. */
    void run() {
        answers();
        List<String> empty = new ArrayList<>();
        for (int i = 0; i < on.graph.nodes().size(); i++)
            if (on.write.blank(on.graph.node(i))) empty.add(DialogueGraph.text(on.graph.node(i), "id"));
        int others = (int) on.flow.rows.stream().filter(l -> l.row().kind() == TalkPage.Kind.PART && !on.write.blank(l.node())).count();
        if (empty.isEmpty() || others == 0) return;
        String now = on.picked == null || on.picked.node() < 0 ? "" : DialogueGraph.text(on.graph.node(on.picked.node()), "id");
        on.change(() -> empty.forEach(id -> on.graph.remove(on.graph.index(id))));
        answers(); // without them an empty answer may lead as the others do
        TalkPage.Row to = empty.contains(now) || on.graph.index(now) < 0 ? null : on.row(on.graph.index(now));
        if (!empty.contains(now) && on.ink != null) return;
        on.pick(to != null ? to : on.flow.rows.isEmpty() ? null : on.flow.rows.get(on.flow.rows.size() - 1).row(), -1);
    }
}
