package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Aim;
import dev.mce.editor.StudioStage.Body;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the studio of one kind of documents shows (D232): its cards, what can be added, and what a card is about in the world. */
abstract class Plan {
    static final int GOLD = 0xC9A24B, BLUE = 0x5C8FE0, GREEN = 0x57A869, VIOLET = 0x9A78D8, RED = 0xD0705C, TEAL = 0x4BA8A8;

    final StudioScreen on;
    final EditorSession session;
    final DocTree tree;
    final FormValues values;

    Plan(StudioScreen on) {
        this.on = on;
        session = on.session;
        tree = on.tree;
        values = on.form.values;
    }

    static Plan of(StudioScreen on) {
        return switch (on.tree.kind) {
            case "quest" -> new QuestPlan(on);
            case "trigger" -> new EventPlan(on);
            case "realm" -> new RealmPlan(on);
            case "role" -> new RolePlan(on);
            case "folk" -> new FolkPlan(on);
            case "panel" -> new PanelPlan(on);
            case "note" -> new NotePlan(on);
            default -> new PersonPlan(on);
        };
    }

    static boolean has(String kind) {
        return kind.matches("quest|trigger|npc|realm|role|folk|panel|note");
    }

    abstract List<Group> groups();

    /** The page has just been opened. */
    void begins() {}

    /** The tiles of what can be added. */
    abstract void tiles(Card c);

    abstract Focus focus(Block b);

    /** What a click in the picture does for this card; "" when it does nothing. */
    String hint(Block b) {
        return "";
    }

    /** Blocks are pointed at, not places to stand. */
    boolean blocks() {
        return false;
    }

    void aimed(Block b, Aim a) {}

    // --- a picture of its own over the world ---

    /** The world is seen as the player sees it. */
    boolean eyes() {
        return false;
    }

    /** What can be done with the mouse here. */
    String hint() {
        return say("hint");
    }

    void place(int left, int top, int right, int bottom) {}

    boolean press(double mx, double my) {
        return false;
    }

    boolean drag(double mx, double my) {
        return false;
    }

    /** @return true when it has changed the document */
    boolean release() {
        return false;
    }

    boolean key(int key) {
        return false;
    }

    void render(net.minecraft.client.gui.GuiGraphics g, double mx, double my) {}

    // --- words ---

    static String say(String key, Object... with) {
        return I18n.get("mce.editor.studio." + key, with);
    }

    String text(JsonObject o, String key) {
        String said = o.has(key) ? tree.text.getOrDefault(Suggest.text(o, key), "") : "";
        return said.equals("...") ? "" : said; // not written yet
    }

    String name(String source, String id) {
        return values.name(source, id);
    }

    static ItemStack thing(String id) {
        ResourceLocation is = ResourceLocation.tryParse(id);
        return is == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(is));
    }

    List<JsonElement> list(String key) {
        return tree.doc.get(key) instanceof JsonArray a ? a.asList() : List.of();
    }

    // --- what happens, which events and quests share ---

    /** Everything a list of actions does, one card each. */
    void actions(List<Block> out, String list, int color) {
        List<JsonElement> all = list(list);
        for (int i = 0; i < all.size(); i++) {
            JsonObject a = all.get(i).getAsJsonObject();
            String path = list + "[" + i + "]", type = Suggest.text(a, "type");
            String gist = values.gist(a, path), head = FormWords.piece("action:" + type, a, i);
            Block b = Block.of(Icon.of(type, NodeWords.icon(a)), color, big(head), gist, path);
            if (a.has("npc")) b = b.of(Suggest.text(a, "npc"));
            else if (a.has("item")) b = b.shows(thing(Suggest.text(a, "item")));
            out.add(b);
        }
    }

    static String big(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + s.substring(1);
    }

    /** One more thing that happens, of the ready ones. */
    void act(String list, String name) {
        ActionPieces.ACTIONS.stream().filter(p -> p.name().equals(name) || p.label().equals(name)).findFirst().ifPresent(p -> put(list, p));
    }

    void put(String list, Piece p) {
        boolean shown = p.name().equals(ErrandPieces.FETCH) || p.name().equals(ErrandPieces.TAKE);
        on.form.put(list, p, path -> {
            on.added(path);
            if (shown) lifted(path);
            on.asks(path);
        });
    }

    /** Which thing in the world is taken by the first step of an errand. */
    private void lifted(String path) {
        session.point.start(on, false, false, new com.google.gson.JsonArray(), marks -> {
            JsonObject errand = Form.row(tree, path).value().getAsJsonObject();
            var at = PointOut.local(FormEdit.frame(session, tree, errand), marks.get(0).block().getCenter());
            errand.getAsJsonArray("steps").get(0).getAsJsonObject().add("pos", at);
            on.added(path);
        });
    }

    void element(String list, String name) {
        Pieces.elements(tree, list).stream().filter(p -> p.label().equals(name)).findFirst().ifPresent(p -> put(list, p));
    }

    void acts(String list) {
        on.menu.open(AddGroups.actions(), p -> put(list, p));
    }

    /** The place an action is about, when it has one. */
    Focus action(JsonObject a) {
        if (a.has("npc")) return person(Suggest.text(a, "npc"));
        if (a.has("pos") || a.has("anchor")) return place(a, "pos", 0);
        return Focus.HERE;
    }

    // --- where ---

    Vec3 at(JsonObject o, String key) {
        var level = Minecraft.getInstance().level;
        String anchor = o.has("anchor") ? Suggest.text(o, "anchor") : Suggest.text(tree.doc, "anchor");
        if (anchor.isEmpty()) return null;
        return session.known
                .place(anchor, level)
                .map(f -> f.toWorld(o.has(key) && DocTree.numbers(o.get(key)) ? StepShots.vec(o, key) : dev.mce.data.model.V3.ZERO))
                .map(v -> new Vec3(v.x(), v.y(), v.z()))
                .orElse(null);
    }

    Focus place(JsonObject o, String key, double ring) {
        Vec3 at = at(o, key);
        if (at == null) return Focus.HERE;
        AABB area = ring > 0
                ? new AABB(at.x - ring, at.y, at.z - ring, at.x + ring, at.y + 0.1, at.z + ring)
                : StudioStage.body(at);
        return new Focus(at, area, ring, List.of());
    }

    /** Where somebody stands, or before the author when nobody has put them anywhere. */
    Focus person(String npc) {
        if (npc.isEmpty()) return Focus.HERE;
        Optional<Vec3> stands = session.known.stands(npc, false).stream().findFirst();
        Vec3 at = stands.orElseGet(Plan::before);
        return new Focus(at, null, 0, List.of(new Body(npc, at, stands.isPresent() ? 0 : Minecraft.getInstance().player.getYRot() + 180, "")));
    }

    static Vec3 before() {
        var p = Minecraft.getInstance().player;
        double a = Math.toRadians(p.getYRot());
        return p.position().add(-Math.sin(a) * 2.6, 0, Math.cos(a) * 2.6);
    }

    /** A place shown by a click is written the way the document counts it. */
    void write(JsonObject o, String key, Vec3 at) {
        tree.history.remember(tree);
        o.add(key, PointOut.local(FormEdit.frame(session, tree, o), at));
    }

    static List<Block> cards() {
        return new ArrayList<>();
    }
}
