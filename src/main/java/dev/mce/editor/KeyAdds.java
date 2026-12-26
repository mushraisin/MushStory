package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Hero;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;

/** What is added to a key from its panel: fields, actions, a way walked by the author. */
final class KeyAdds {
    private KeyAdds() {}

    static void wire(KeyPanel p, Runnable all, AddMenu menu, ScenePlace place, Consumer<String> told, Screen screen) {
        p.all = all;
        p.actions = then -> menu.open(AddGroups.actions(), then);
        p.walk = (of, then) -> told.accept(place.walk(screen, of, then));
        p.place = (of, then) -> place.mark(screen, of, then);
        p.lean = key -> {
            String no = place.need(() -> told.accept(LeanKeys.put(p.tree, key, place.frame(), p.changed)));
            if (!no.isEmpty()) told.accept(no);
        };
    }

    /** One of the lines that do something. */
    static void press(KeyPanel p, KeyLine l) {
        if (l.name().equals(KeyLines.ADD)) action(p, l);
        if (l.name().equals(KeyLines.WAY)) way(p, l);
        if (l.name().equals(KeyLines.BLOCK) && p.lean != null) p.lean.accept(l.of());
        if (l.name().equals(KeyLines.OWN)) {
            String field = l.value().getAsString();
            own(p, new KeyLine(field, l.of().get(field), true, false, l.of(), l.path(), l.depth()));
        }
    }

    /** A movement is picked by its look. */
    static boolean move(KeyPanel p, KeyLine l, List<Suggest.Option> all) {
        String track = p.path.startsWith("tracks[") ? p.path.substring(0, p.path.indexOf(']') + 1) : "";
        DocTree.Row r = track.isEmpty() ? null : Form.row(p.tree, track);
        JsonElement target = r == null ? null : r.value().getAsJsonObject().get("target");
        String who = l.of().has("npc")
                ? l.of().get("npc").getAsString()
                : target == null ? Hero.ME : MovesScreen.body(p.tree, target.getAsString());
        MovesScreen.ask(new MovesScreen.Ask(
                l.name(),
                who,
                l.value().isJsonPrimitive() ? l.value().getAsString() : "",
                all,
                id -> p.put(l, new JsonPrimitive(id)),
                Minecraft.getInstance().screen instanceof StageScreen
                        ? id -> own(p, new KeyLine(l.name(), new JsonPrimitive(id), l.there(), l.extra(), l.of(), l.path(), l.depth()))
                        : null,
                null));
        return true;
    }

    /** The movement or the effect of a field, changed for this story. */
    static void own(KeyPanel p, KeyLine at) {
        if (!(Minecraft.getInstance().screen instanceof StageScreen s)) return;
        String kind = Suggest.source(p.tree, p.row(at));
        s.message = OwnCopy.open(
                s.session, p.tree, kind, at.value().getAsString(), own -> p.put(at, new JsonPrimitive(own)));
    }

    /** A movement inside an action is changed with a pencil: there are many lines already (D138). */
    private static boolean pencil(KeyPanel p, KeyLine l) {
        return l.of() != p.key && !l.name().startsWith("#") && OwnCopy.offered(p.tree, p.row(l));
    }

    static boolean pencil(KeyPanel p, KeyLine l, double mx) {
        int x = p.left + KeyPanel.WIDTH - KeyPanel.VALUE;
        return mx >= x - 17 && mx < x - 4 && pencil(p, l);
    }

    static void pencil(KeyPanel p, GuiGraphics g, Font font, KeyLine l, int y, double mx) {
        if (!pencil(p, l)) return;
        boolean hot = pencil(p, l, mx);
        Icon.PENCIL.draw(g, p.left + KeyPanel.WIDTH - KeyPanel.VALUE - 15, y + 2, hot ? Ui.gold() : Ui.off());
        if (!hot) return;
        String words = I18n.get("mce.editor.own.change");
        StageScreen.told(g, font, words, p.left - font.width(words) - 14, y - 1);
    }

    /** One more action, or one more part of an action. */
    static void action(KeyPanel p, KeyLine l) {
        List<Piece> items = ActionPieces.ITEMS.get(l.value().getAsString());
        Consumer<Piece> add = x -> {
            p.tree.history.remember(p.tree);
            JsonArray list = l.of().getAsJsonArray(l.value().getAsString());
            list.add(Pieces.make(x, p.tree, p.known, null));
            p.changed.run();
        };
        if (items != null) add.accept(items.get(0));
        else if (p.actions != null) p.actions.accept(add);
    }

    static void more(KeyPanel p, KeyLine at, List<Piece> more) {
        List<Suggest.Option> all = more.stream()
                .map(x -> new Suggest.Option(x.name(), FormWords.field(p.kind(at), x.name())))
                .toList();
        p.box.open(all, o -> {
            Piece x = more.get(all.indexOf(o));
            JsonElement v = JsonParser.parseString(x.json());
            KeyLine l = new KeyLine(x.name(), v, false, true, at.of(), at.path(), at.depth());
            boolean word = v.isJsonPrimitive() && !v.getAsString().startsWith("@text");
            if (word && p.values(l)) return; // right away what it is
            p.put(l, Pieces.make(x, p.tree, p.known, null));
        });
    }

    static void way(KeyPanel p, KeyLine l) {
        if (p.walk == null) return;
        p.walk.accept(l.of(), points -> {
            p.tree.history.remember(p.tree);
            l.of().add(l.value().getAsString(), points);
            p.changed.run();
        });
    }
}
