package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.runtime.scene.Worlds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;

/** Where a story can lead (D231): locations of the author, worlds, gates and marks, by their names. */
final class Places {
    private Places() {}

    /** The marks set in this world, and every world besides. */
    static List<Suggest.Option> all(List<Suggest.Option> set) {
        List<Suggest.Option> out = new ArrayList<>();
        for (Suggest.Option o : set) if (!o.value().startsWith("world_")) out.add(o);
        for (ResourceLocation w : worlds()) out.add(new Suggest.Option(Worlds.name(w), I18n.get("mce.editor.place.world", name(w))));
        return out;
    }

    private static List<ResourceLocation> worlds() {
        var net = Minecraft.getInstance().getConnection();
        if (net == null) return List.of();
        return net.levels().stream().map(l -> l.location()).filter(Worlds::own).sorted().toList();
    }

    static String name(ResourceLocation world) {
        return Called.of("dimension", world.toString()).orElseGet(() -> {
            String s = world.getPath().replace('_', ' ').replace('/', ' ');
            return s.isEmpty() ? world.toString() : s.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + s.substring(1);
        });
    }

    /** What a place is called, for one line. */
    static String called(EditorSession session, String place) {
        return place.isEmpty() ? I18n.get("mce.editor.place.none") : session.known.called("anchor", place);
    }

    /** Lets the author choose one. @param not a place that makes no sense here, or empty */
    static void pick(Screen back, EditorSession session, String title, String not, Consumer<String> then) {
        PickScreen s = new PickScreen(back, title);
        List<String> stages = new ArrayList<>();
        for (var o : session.known.stages()) {
            String id = o.get("id").getAsString();
            stages.add(id);
            s.add("mce.editor.place.stages", Icon.PLANET, o.get("label").getAsString(), "", id);
        }
        for (ResourceLocation w : worlds())
            s.add("mce.editor.place.worlds", Icon.WORLD, name(w), "", Worlds.name(w));
        for (Suggest.Option o : session.known.of("anchor")) {
            String id = o.value();
            if (id.equals(not) || id.startsWith("world_") || stages.contains(id)) continue;
            boolean gate = id.startsWith("gate_");
            String name = !o.label().isBlank() ? o.label() : gate ? I18n.get("mce.editor.place.gate", id.substring(5)) : DocWords.plain(id);
            s.add(gate ? "mce.editor.place.gates" : "mce.editor.place.marks", gate ? Icon.OPEN : Icon.REACH, name, "", id);
        }
        s.does("mce.editor.place.new", Icon.PLUS, () -> Minecraft.getInstance().setScreen(new StagesScreen(back, session)));
        s.then(then);
        Minecraft.getInstance().setScreen(s);
    }

}
