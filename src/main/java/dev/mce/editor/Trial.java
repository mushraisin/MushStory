package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.DraftWordsEvent;
import dev.mce.client.LookOverEvent;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Looks at one action of a form in the game, saved or not (D93): the editor steps aside, and its key brings it back to
 * the same place while the server takes back what the action did.
 */
final class Trial {
    private final EditorSession session;
    private final KeyMapping key;
    private Screen back;
    private boolean asked, goes;

    Trial(EditorSession session, KeyMapping key) {
        this.session = session;
        this.key = key;
        NeoForge.EVENT_BUS.addListener(LookOverEvent.class, e -> end());
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, e -> render(e.getGuiGraphics()));
        NeoForge.EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, e -> {
            boolean writes = e.getScreen().getFocused() instanceof EditBox;
            if (!goes || writes || !key.matches(e.getKeyCode(), e.getScanCode())) return;
            e.setCanceled(true);
            end();
        });
    }

    /** Whether this part of a document is something that can be looked at alone. */
    static boolean can(DocTree tree, DocTree.Row r) {
        if (!(r.value() instanceof JsonObject o) || !o.has("type") || r.index() < 0) return false;
        if (!Pieces.context(tree, r.path(), o).startsWith("action:")) return false;
        boolean ends = o.has("on") && !o.get("on").getAsBoolean()
                || o.get("type").getAsString().endsWith("_stop");
        return !ends;
    }

    void begin(DocTree tree, JsonElement action) {
        back = Minecraft.getInstance().screen;
        asked = true;
        words(tree.text);
        JsonObject body = new JsonObject();
        body.add("try", action);
        body.addProperty("story", tree.ns);
        session.send(body);
    }

    /** @return whether the answer of the server was for this */
    boolean answer(JsonObject r) {
        if (!asked || !r.has("message")) return false;
        asked = false;
        goes = r.get("message").getAsString().equals("mce.editor.try.goes");
        if (goes) Minecraft.getInstance().setScreen(null);
        else words(Map.of());
        return goes;
    }

    boolean running() {
        return goes;
    }

    void end() {
        if (!goes) return;
        goes = false;
        words(Map.of());
        session.request("untry", "", "");
        Minecraft.getInstance().setScreen(back);
        back = null;
    }

    /** The player has left the world. */
    void forget() {
        goes = asked = false;
        back = null;
    }

    private static void words(Map<String, String> words) {
        NeoForge.EVENT_BUS.post(new DraftWordsEvent(Map.copyOf(words)));
    }

    void render(GuiGraphics g) {
        if (!goes || Minecraft.getInstance().options.hideGui) return;
        var font = Minecraft.getInstance().font;
        String s = I18n.get("mce.editor.try.back", Keys.label(key));
        g.fill(4, 4, 14 + font.width(s), 18, Ui.deep(0xB0));
        g.drawString(font, s, 9, 7, Ui.text(), false);
    }
}
