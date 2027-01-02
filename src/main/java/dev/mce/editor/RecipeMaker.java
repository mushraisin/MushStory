package dev.mce.editor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Puts a recipe into the author's story: one document after another, each after the server took the last. */
final class RecipeMaker {
    private final Recipe recipe;
    private final String id, locale;
    private final EditorSession session;
    private final List<DocTree> all;
    private final Deque<Runnable> left = new ArrayDeque<>();
    private final int steps;

    RecipeMaker(Recipe recipe, String id, String name, EditorSession session, String locale) {
        this.recipe = recipe;
        this.id = id;
        this.session = session;
        this.locale = locale;
        all = recipe.documents(id, I18n::get);
        for (DocTree t : all) // others have a title
            if (t.id.equals(id) && List.of("scene", "dialogue", "trigger").contains(t.kind)) t.call(name);
        recipe.place(id).ifPresent(p -> left.add(() -> {
            if (recipe.body().has("builds")) session.request("blocks", recipe.name(), id.substring(0, id.indexOf(':') + 1) + p);
            else session.request("anchor", "scene", p);
        }));
        left.add(() -> session.saveAll(all, locale));
        if (recipe.body().has("stands")) left.add(() -> session.request("people", recipe.name(), id));
        steps = left.size();
    }

    /** Sends the next one; what to tell, or an empty text when all is saved. */
    String next() {
        Runnable step = left.poll();
        if (step == null) return "";
        step.run();
        return I18n.get("mce.editor.home.making", steps - left.size(), steps);
    }

    /** The character stands before the author, or the main document is open. */
    void show(Screen back) {
        Minecraft mc = Minecraft.getInstance();
        session.request("list", "", "");
        var who = recipe.spawn(id);
        if (who.isEmpty()) {
            DocTree main = recipe.main(all, id);
            main.saved();
            Opened.show(back, session, main, locale);
            if (I18n.exists(recipe.key("done"))) mc.gui.getChat().addMessage(Component.translatable(recipe.key("done")));
            return;
        }
        session.remember("npc", who.get());
        session.remember(recipe.main(all, id).kind, id);
        session.request("play", "npc", who.get());
        mc.setScreen(null);
        mc.gui.getChat().addMessage(Component.translatable(recipe.key("done")));
    }
}
