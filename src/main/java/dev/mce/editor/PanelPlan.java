package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** A panel on the screen of the player (D236): how it opens, and the parts it is made of, in the order they are drawn. */
final class PanelPlan extends Plan {
    private static final String ITSELF = "name window dim", OPENS = "always key hides", PARTS = "parts";

    private final PanelBoard board = new PanelBoard(this);

    PanelPlan(StudioScreen on) {
        super(on);
    }

    private boolean is(String key) {
        return tree.doc.has(key) && tree.doc.get(key).getAsBoolean();
    }

    @Override
    List<Group> groups() {
        JsonObject d = tree.doc;
        List<Block> itself = cards(), parts = cards();
        String name = text(d, "name");
        itself.add(Block.own(Icon.FIELD, BLUE, say("panel.itself"), say(is("window") ? "panel.window" : "panel.there") + (name.isEmpty() ? "" : "\n" + name), ITSELF));
        String key = d.has("key") ? EditorText.value("panel_key", Suggest.text(d, "key")) : "";
        String opens = !key.isEmpty() ? say("panel.key", key) : is("always") && !is("window") ? say("panel.always") : say("panel.action");
        itself.add(Block.own(Icon.PLAY, TEAL, say("panel.opens"), opens, OPENS));
        if (d.has("require")) itself.add(Block.own(Icon.BRANCH, VIOLET, say("panel.if"), values.condition(d.get("require")), "require"));
        else itself.add(Block.empty(Icon.BRANCH, say("event.no_if"), () -> on.offer("require")));
        List<JsonElement> all = list(PARTS);
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            String kind = PanelPieces.kind(o), words = text(o, "text");
            if (words.isEmpty() && o.has("of")) words = source(Suggest.text(o, "of"));
            if (words.isEmpty() && kind.equals("p_slot")) words = String.valueOf(o.has("slot") ? o.get("slot").getAsInt() : 0);
            Block b = Block.of(icon(kind), color(kind), big(FormWords.piece("drawn:" + kind, i)), words, PARTS + "[" + i + "]");
            parts.add(o.has("item") ? b.shows(thing(Suggest.text(o, "item"))) : b);
        }
        parts.add(Block.empty(Icon.PLUS, say("panel.part"), () -> on.list(PARTS)));
        return List.of(new Group(say("panel.head"), "", itself), new Group(say("panel.parts"), PARTS, parts));
    }

    private String source(String of) {
        return of.contains(":") ? name("variable", of) : EditorText.value("panel_of", of);
    }

    private static Icon icon(String kind) {
        return switch (kind) {
            case "p_text" -> Icon.TEXT;
            case "p_bar" -> Icon.VARIABLES;
            case "p_row" -> Icon.STAR;
            case "p_item" -> Icon.COLLECT;
            case "p_slot" -> Icon.FIELD;
            case "p_button" -> Icon.PLAY;
            case "p_picture" -> Icon.CAMERA;
            default -> Icon.OPEN;
        };
    }

    private static int color(String kind) {
        return switch (kind) {
            case "p_text" -> GOLD;
            case "p_bar", "p_row" -> RED;
            case "p_item", "p_slot" -> GREEN;
            case "p_button" -> VIOLET;
            default -> BLUE;
        };
    }

    @Override
    void tiles(Card c) {
        for (String k : List.of("text", "bar", "row", "item", "slot", "button", "picture", "box"))
            c.tile(icon("p_" + k), say("panel.tile." + k), false, () -> element(PARTS, "p_" + k));
        c.tile(Icon.COPY, say("panel.ready"), false, this::ready);
        c.button(Icon.CAMERA, say("panel.screen", board.wide(), board.high()), board::screen);
    }

    /** Several parts at once. */
    private void ready() {
        on.ask(PanelPieces.READY.stream().map(n -> new Suggest.Option(n, say("panel.ready." + n))).toList(), this::add);
    }

    private void add(String ready) {
        tree.history.remember(tree);
        JsonArray to = tree.doc.getAsJsonArray(PARTS);
        int first = to.size();
        for (String s : PanelPieces.ready(ready)) to.add(JsonParser.parseString(s));
        JsonArray hides = tree.doc.has("hides") ? tree.doc.getAsJsonArray("hides") : new JsonArray();
        for (String h : PanelPieces.insteadOf(ready)) if (!hides.contains(new JsonPrimitive(h))) hides.add(h);
        if (!hides.isEmpty()) tree.doc.add("hides", hides);
        if (ready.equals("bag") && first == 0) { // an empty panel becomes the window of the inventory
            tree.doc.addProperty("window", true);
            tree.doc.addProperty("always", false);
            if (!tree.doc.has("key")) tree.doc.addProperty("key", "inventory");
        }
        tree.dirty = true;
        on.added(PARTS + "[" + first + "]");
    }

    @Override
    Focus focus(Block b) {
        return Focus.HERE;
    }

    // --- the board ---

    @Override
    boolean eyes() {
        return true;
    }

    @Override
    String hint() {
        return say("panel.hint");
    }

    int picked() {
        Block b = on.picked();
        return b != null && b.path().startsWith(PARTS) ? b.index() : -1;
    }

    void pick(int i) {
        if (i != picked()) on.pick(Block.of(Icon.FIELD, 0, "", "", PARTS + "[" + i + "]"));
    }

    JsonObject part(int i) {
        return tree.doc.getAsJsonArray(PARTS).get(i).getAsJsonObject();
    }

    @Override
    void place(int left, int top, int right, int bottom) {
        board.place(left, top, right, bottom);
    }

    @Override
    boolean press(double mx, double my) {
        return board.press(mx, my);
    }

    @Override
    boolean drag(double mx, double my) {
        return board.drag(mx, my);
    }

    @Override
    boolean release() {
        return board.release();
    }

    @Override
    boolean key(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT -> board.nudge(-1, 0);
            case GLFW.GLFW_KEY_RIGHT -> board.nudge(1, 0);
            case GLFW.GLFW_KEY_UP -> board.nudge(0, -1);
            case GLFW.GLFW_KEY_DOWN -> board.nudge(0, 1);
            default -> false;
        };
    }

    @Override
    void render(GuiGraphics g, double mx, double my) {
        board.render(g, mx, my);
    }
}
