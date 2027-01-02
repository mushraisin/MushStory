package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Body;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;

/** Characters who belong together (D281): who they are, what they think of the players, how they hear of it, what they say. */
final class FolkPlan extends Plan {
    private static final String WHO = "name about item color shown common", NEWS = "news late", POINT = "!point";

    private final FolkScale scale = new FolkScale(this);

    FolkPlan(StudioScreen on) {
        super(on);
    }

    @Override
    List<Group> groups() {
        JsonObject d = tree.doc;
        List<Block> itself = cards(), steps = cards(), deeds = cards(), news = cards(), others = cards(), lines = cards(), chats = cards();
        String about = text(d, "about");
        Block who = Block.own(Icon.NPC, GREEN, say("folk.who"), text(d, "name") + (about.isEmpty() ? "" : "\n" + about), WHO);
        itself.add(d.has("item") ? who.shows(thing(Suggest.text(d, "item"))) : who);
        List<JsonElement> all = list("members");
        for (int i = 0; i < all.size(); i++) {
            String npc = all.get(i).getAsString();
            itself.add(Block.of(Icon.NPC, TEAL, name("npc", npc), "", "members[" + i + "]").of(npc));
        }
        itself.add(Block.empty(Icon.PLUS, say("folk.member"), this::member));
        all = list("steps");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            boolean talks = !o.has("talks") || o.get("talks").getAsBoolean();
            List<String> words = new ArrayList<>(List.of(say("folk.from", whole(FolkScale.number(o, "from", 0)))));
            if (!talks) words.add(o.has("says") ? text(o, "says") : say("folk.silent"));
            double prices = FolkScale.number(o, "prices", 100);
            if (prices != 100) words.add(say("folk.prices", whole(prices)));
            if (o.get("then") instanceof JsonArray a && !a.isEmpty()) words.add(say("folk.then", a.size()));
            steps.add(Block.of(talks ? Icon.STAR : Icon.LOCK, GOLD, text(o, "name"), String.join("\n", words), "steps[" + i + "]"));
        }
        if (all.isEmpty()) steps.add(Block.empty(Icon.PENCIL, say("folk.own"), this::own));
        else steps.add(Block.empty(Icon.PLUS, say("folk.step"), () -> on.list("steps")));
        all = list("deeds");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            double much = FolkScale.number(o, "much", -10);
            Block b = Block.of(much < 0 ? Icon.ALERT : Icon.GIVE, much < 0 ? RED : GREEN, big(EditorText.value("to", Suggest.text(o, "to"))),
                    (much > 0 ? "+" : "") + whole(much) + "\n" + text(o, "says"), "deeds[" + i + "]");
            deeds.add(o.has("item") ? b.shows(thing(Suggest.text(o, "item"))) : b);
        }
        deeds.add(Block.empty(Icon.PLUS, say("folk.deed"), () -> on.list("deeds", "says")));
        boolean word = Suggest.text(d, "news").equals("by_word");
        news.add(Block.own(word ? Icon.TALK : Icon.SOUND, BLUE, big(EditorText.value("news", word ? "by_word" : "at_once")),
                word ? say("folk.word", whole(FolkScale.number(d, "late", 60))) : say("folk.at_once"), NEWS));
        actions(news, "caught", BLUE);
        if (word) news.add(Block.empty(Icon.PLUS, say("folk.caught"), () -> acts("caught")));
        all = list("others");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            double share = FolkScale.number(o, "share", 0.5);
            others.add(Block.of(share < 0 ? Icon.KILL : Icon.STAR, share < 0 ? RED : GREEN, name("folk", Suggest.text(o, "folk")),
                    say(share < 0 ? "folk.enemies" : "folk.friends", Math.round(Math.abs(share) * 100)), "others[" + i + "]"));
        }
        others.add(Block.empty(Icon.PLUS, say("folk.other"), () -> on.list("others")));
        all = list("lines");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            lines.add(Block.of(Icon.TEXT, VIOLET, text(o, "text").isEmpty() ? say("folk.line") : text(o, "text"), when(o), "lines[" + i + "]"));
        }
        lines.add(Block.empty(Icon.PLUS, say("folk.line"), () -> on.list("lines")));
        all = list("chats");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            List<String> says = new ArrayList<>();
            if (o.get("says") instanceof JsonArray a) for (JsonElement e : a) says.add("- " + tree.text.getOrDefault(e.getAsString(), ""));
            chats.add(Block.of(Icon.TALK, VIOLET, when(o).isEmpty() ? say("folk.chat") : when(o), String.join("\n", says), "chats[" + i + "]"));
        }
        chats.add(Block.empty(Icon.PLUS, say("folk.chat"), () -> on.list("chats")));
        return List.of(
                new Group(say("folk.itself"), "members", itself),
                new Group(say("folk.steps"), "steps", steps),
                new Group(say("folk.deeds"), "deeds", deeds),
                new Group(say("folk.news"), "caught", news),
                new Group(say("folk.lines"), "lines", lines),
                new Group(say("folk.chats"), "chats", chats),
                new Group(say("folk.others"), "others", others));
    }

    private static String whole(double d) {
        return d == Math.rint(d) ? "" + (long) d : "" + d;
    }

    /** At which steps it is said, by their names. */
    private String when(JsonObject o) {
        double from = FolkScale.number(o, "from", 0), to = FolkScale.number(o, "to", 100);
        String at = "";
        if (from > 0 || to < 100) {
            String a = scale.called(from), b = scale.called(Math.max(from, to < 100 ? to - 0.5 : to));
            at = a.equals(b) ? a : a + " - " + b;
        }
        String only = o.has("require") ? values.condition(o.get("require")) : "";
        return at + (at.isEmpty() || only.isEmpty() ? "" : "\n") + only;
    }

    /** One more of them: by name, or by a click on who stands near. */
    private void member() {
        List<String> now = list("members").stream().map(JsonElement::getAsString).toList();
        List<Suggest.Option> all = new ArrayList<>(EditorText.named("npc", session.known.of("npc")));
        all.removeIf(o -> now.contains(o.value()));
        List<Suggest.Option> shown = new ArrayList<>(all);
        if (WhoPick.near(all)) shown.add(0, new Suggest.Option(POINT, I18n.get("mce.editor.point.npc")));
        on.ask(shown, v -> {
            if (v.equals(POINT)) session.who.start(all, this::join);
            else join(v);
        });
    }

    private void join(String npc) {
        tree.history.remember(tree);
        if (!tree.doc.has("members")) tree.doc.add("members", new JsonArray());
        JsonArray all = tree.doc.getAsJsonArray("members");
        all.add(new JsonPrimitive(npc));
        tree.dirty = true;
        on.chosen("members[" + (all.size() - 1) + "]");
    }

    /** A character was sent here from its own page. */
    @Override
    void begins() {
        String who = session.joins;
        session.joins = null;
        if (who != null && !list("members").contains(new JsonPrimitive(who))) join(who);
    }

    private void own() {
        on.form.enter();
        tree.history.remember(tree);
        scale.own();
        on.added("steps[0]");
    }

    @Override
    void tiles(Card c) {
        c.tile(Icon.NPC, say("folk.member_short"), false, this::member);
        c.tile(Icon.ALERT, say("folk.deed_short"), false, () -> on.list("deeds", "says"));
        c.tile(Icon.TEXT, say("folk.line_short"), false, () -> element("lines", "folk_line"));
        c.tile(Icon.TALK, say("folk.chat_short"), false, () -> element("chats", "folk_chat"));
        c.tile(Icon.STAR, say("folk.step_short"), false, () -> {
            if (tree.doc.has("steps")) element("steps", "folk_step");
            else own();
        });
        c.tile(Icon.PLUS, say("more"), false, () -> on.fields());
    }

    /** The one of the card where they stand, else all of them in a row. */
    @Override
    Focus focus(Block b) {
        if (b != null && !b.who().isEmpty()) return person(b.who());
        var p = Minecraft.getInstance().player;
        List<JsonElement> all = list("members");
        if (all.isEmpty() || p == null) return Focus.HERE;
        Vec3 at = before(), way = p.position().subtract(at).multiply(1, 0, 1).normalize(), side = new Vec3(-way.z, 0, way.x);
        List<Body> bodies = new ArrayList<>();
        int n = Math.min(7, all.size());
        for (int i = 0; i < n; i++) {
            double off = (n - 1) / 2.0 - i; // the first of them on the left
            bodies.add(new Body(all.get(i).getAsString(), at.add(side.scale(off * 0.95)).subtract(way.scale(1.2 - Math.abs(off) * 0.25)), p.getYRot() + 180 + (float) off * 7, ""));
        }
        return new Focus(at, null, 0, bodies);
    }

    /** All of them stand before the author; who has a place in the world is looked at there. */
    @Override
    boolean eyes() {
        Block b = on.picked();
        return b == null || b.who().isEmpty() || session.known.stands(b.who(), false).isEmpty();
    }

    // --- the scale over the picture ---

    @Override
    String hint() {
        return say("folk.hint");
    }

    @Override
    void place(int left, int top, int right, int bottom) {
        scale.place(left, top, right);
    }

    @Override
    boolean press(double mx, double my) {
        return scale.press(mx, my);
    }

    @Override
    boolean drag(double mx, double my) {
        return scale.drag(mx);
    }

    @Override
    boolean release() {
        return scale.release();
    }

    @Override
    void render(GuiGraphics g, double mx, double my) {
        scale.render(g, mx, my);
    }
}
