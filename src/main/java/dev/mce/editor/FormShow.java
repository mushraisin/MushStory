package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.NpcLookEvent;
import dev.mce.data.model.Hero;
import dev.mce.runtime.story.GeoFiles;
import java.util.List;
import java.util.function.Consumer;
import net.neoforged.neoforge.common.NeoForge;

/** Whom a part of a form is about, and the movements for them (D93, D145). */
final class FormShow {
    private final DocTree tree;
    /** Asks for a skin from the author's computer; null where nobody waits for one. */
    Runnable file;
    /** Opens the wardrobe and gives the skin back; null where nobody waits for one. */
    Dresser dresser;

    interface Dresser {
        void dress(JsonObject model, java.util.function.BiConsumer<String, Boolean> then);
    }

    /** In a talk: asks where to, or to whom. */
    TalkWhere asks;

    FormShow(DocTree tree) {
        this.tree = tree;
    }

    /** Of the animations only those this body can do: what a 3D model brings along is for that model alone. */
    List<Suggest.Option> fit(DocTree.Row r, List<Suggest.Option> all) {
        String who = who(r.path());
        if (who == null || !Suggest.source(tree, r).equals("animation")) return all;
        var body = NeoForge.EVENT_BUS.post(new NpcLookEvent(who)).body();
        String model = body == null ? "" : body.geo().model();
        String own = model.substring(model.lastIndexOf('/') + 1).replace(GeoFiles.GEO, "");
        return all.stream()
                .filter(o -> !o.label().startsWith("3D ")
                        || body != null
                                && List.of(o.label().substring(3).split(", ")).contains(own))
                .toList();
    }

    /** Opens the window of all movements for a field of that kind (D145). */
    boolean ask(DocTree.Row r, List<Suggest.Option> all, FormEdit edits, EditorSession session, Consumer<Suggest.Link> follow) {
        if (asks != null && asks.field(r)) return true;
        if (Suggest.source(tree, r).equals("skin")) return skin(r, all, edits, session);
        if (!Suggest.source(tree, r).equals("animation")) return false;
        String who = who(r.path());
        boolean makes = all.stream().anyMatch(o -> o.value().equals(FormEdit.NEW));
        MovesScreen.ask(new MovesScreen.Ask(
                r.key(),
                who == null ? Hero.ME : who,
                r.value().isJsonPrimitive() ? r.value().getAsString() : "",
                all,
                id -> edits.choose(r, id),
                id -> OwnCopy.open(session, tree, "animation", id, own -> edits.choose(r, own)),
                makes ? () -> edits.chosen(session, r, new Suggest.Option(FormEdit.NEW, ""), follow) : null));
        return true;
    }

    private boolean skin(DocTree.Row r, List<Suggest.Option> all, FormEdit edits, EditorSession session) {
        if (!(r.parent() instanceof JsonObject model)) return false;
        String now = r.value().getAsString();
        java.util.function.BiConsumer<String, Boolean> take = (id, slim) -> {
            edits.choose(r, id);
            if (slim) model.addProperty("slim", true);
            else model.remove("slim");
            OurSkins.suit(model, id);
        };
        if (dresser == null) { // somebody changes in the middle of a story
            String who = who(r.path());
            Clothing.pick(session, tree.ns, who == null ? Hero.ME : who, model, take);
            return true;
        }
        SkinsScreen.ask(new SkinsScreen.Ask(model, now, all, take, file, m -> dresser.dress(m, take)));
        return true;
    }

    /** Who a part is about: somebody named in it or around it, "me" for the player, null for nobody. */
    String who(String path) {
        for (String at = path; !at.isEmpty(); at = at.contains(".") ? at.substring(0, at.lastIndexOf('.')) : "") {
            DocTree.Row r = Form.row(tree, at);
            if (r == null || !(r.value() instanceof JsonObject o)) continue;
            for (String key : new String[] {"hero", "npc", "speaker", "giver"})
                if (o.get(key) instanceof JsonPrimitive p) return p.getAsString();
        }
        return tree.kind.equals("npc") ? tree.id : null;
    }
}
