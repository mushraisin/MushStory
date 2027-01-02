package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.Cue;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.Errand.How;
import dev.mce.editor.CutMenu.Line;
import dev.mce.editor.TalkFlow.Laid;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;

/**
 * Before somebody goes, looks or takes something, the author says where, to whom or what (D220): a place is shown in
 * the world, several of them are a way, people are picked by name, things in their own window.
 */
final class TalkWhere {
    /** So long one sits or works on the way when there is more of it. */
    private static final double RESTS = 3;

    private final TalkScreen on;
    private final TalkHand hand;
    private final SuggestBox box;
    /** Who does it. */
    private String who = "";
    /** It becomes a part of its own, not something at a word of the picked line. */
    private boolean apart;

    private double x, y;

    TalkWhere(TalkScreen on, TalkHand hand, SuggestBox box) {
        this.on = on;
        this.hand = hand;
        this.box = box;
    }

    private static String say(String key, Object... with) {
        return I18n.get("mce.editor.where." + key, with);
    }

    private String name(String person) {
        return on.stage.say.person(person);
    }

    private void begin(boolean apart) {
        this.apart = apart;
        who = on.stage.who();
        Minecraft mc = Minecraft.getInstance();
        var w = mc.getWindow();
        x = mc.mouseHandler.xpos() * w.getGuiScaledWidth() / w.getScreenWidth();
        y = mc.mouseHandler.ypos() * w.getGuiScaledHeight() / w.getScreenHeight();
    }

    private void open(List<Line> lines) {
        on.stage.mouse.menu.open(name(who), x, y, lines);
    }

    // --- the buttons ---

    /** Everything somebody can do, as a part of its own between the lines. */
    void all() {
        begin(true);
        List<Line> out = new ArrayList<>();
        for (Piece p : CuePieces.ALL) {
            JsonObject cue = new JsonObject();
            cue.addProperty("act", p.name());
            out.add(new Line(TalkWords.icon(cue), EditorText.option(p).label(), "", () -> next(p.name())));
        }
        open(out);
    }

    /** One of the deeds at the word that is worked on. */
    void deed(String act) {
        begin(false);
        next(act);
    }

    /** One of the deeds as a part of its own between the lines. */
    void part(String act) {
        begin(true);
        next(act);
    }

    private void next(String act) {
        switch (act) {
            case "go", "use", "follow", "come", "leave" -> somebody(this::go, false);
            case "look" -> somebody(this::look, false);
            case "until" -> somebody(this::until, false);
            case "wear" -> somebody(this::dress, true);
            case "face" -> somebody(this::face, false);
            case "give", "take", "hold" -> somebody(this::things, true);
            default -> does(act, c -> {});
        }
    }

    /** The player goes and looks where they want; without anybody else the first one has to be made. */
    private void somebody(Runnable menu, boolean player) {
        if (who.equals(Cue.PLAYER) && !player) who = people(false).stream().findFirst().orElse("");
        if (who.isEmpty() || people(false).isEmpty()) {
            box.near(x, y + 8);
            box.open(on.session.known.of("npc"), o -> {
                who = Newcomer.take(on.session, on.tree.ns, o.value());
                menu.run();
            });
            Newcomer.offer(box);
        } else menu.run();
    }

    private List<String> people(boolean player) {
        List<String> out = new ArrayList<>(Cast.of(on.tree.doc));
        if (player) out.add(Cue.PLAYER);
        return out;
    }

    /** Another one does it. */
    private void other(List<Line> out, Runnable menu, boolean player) {
        List<String> all = people(player);
        if (all.size() < 2) return;
        String next = all.get((all.indexOf(who) + 1) % all.size());
        out.add(Line.GAP);
        out.add(new Line(Icon.NPC, say("other", name(next)), "", () -> {
            who = next;
            menu.run();
        }));
    }

    private void go() {
        List<Line> out = new ArrayList<>();
        out.add(new Line(Icon.WALK, say("place"), "", () -> shown("go")));
        for (String p : people(true)) {
            if (p.equals(who)) continue;
            out.add(new Line(Icon.REACH, say("to", name(p)), "", () -> does("go", c -> c.addProperty("to", p))));
        }
        for (String p : people(true)) {
            if (p.equals(who)) continue;
            out.add(new Line(Icon.LEAD, say("beside", name(p)), "", () -> does("follow", c -> c.addProperty("to", p))));
        }
        out.add(Line.GAP);
        out.add(new Line(Icon.SPAWN, say("come"), "", () -> shown("come")));
        out.add(new Line(Icon.LEAVE, say("leave"), "", () -> shown("leave")));
        out.add(new Line(Icon.LEAVE, say("vanish"), "", () -> does("leave", c -> c.remove("pos"))));
        out.add(new Line(Icon.LOOP, say("free"), "", () -> does("free", c -> {})));
        other(out, this::go, false);
        open(out);
    }

    /** Whose work the talk waits for. */
    private void until() {
        List<String> all = people(false);
        if (all.size() < 2) until(all.get(0));
        else open(all.stream().map(p -> new Line(Icon.NPC, say("until", name(p)), "", () -> until(p))).toList());
    }

    private void until(String whom) {
        does("until", c -> c.addProperty("who", whom));
    }

    private void look() {
        List<Line> out = new ArrayList<>();
        for (String p : people(true)) {
            if (p.equals(who)) continue;
            out.add(new Line(Icon.EYE, say("look", name(p)), "", () -> does("look", c -> c.addProperty("to", p))));
        }
        out.add(new Line(Icon.EYE, say("place"), "", () -> shown("look")));
        for (String to : new String[] {Cue.AWAY, Cue.DOWN})
            out.add(new Line(Icon.EYE, name(to), "", () -> does("look", c -> c.addProperty("to", to))));
        other(out, this::look, false);
        open(out);
    }

    /** What is on the face, and then for how long. */
    private void face() {
        List<Line> out = new ArrayList<>();
        for (Mood m : Mood.values())
            out.add(new Line(Icon.FACE, EditorText.value("mood", m.id), "", () -> lasts(c -> c.addProperty("mood", m.id))));
        out.add(Line.GAP);
        out.add(new Line(Icon.FACE, say("face_other"), "", () -> does("face", c -> {
            c.remove("mood");
            c.addProperty("anim", "mce:face_think");
        })));
        other(out, this::face, false);
        open(out);
    }

    private void lasts(Consumer<JsonObject> what) {
        open(List.of(
                new Line(Icon.FACE, say("face_talk"), "", () -> does("face", what)),
                new Line(Icon.PAUSE, say("face_seconds"), "", () -> does("face", what.andThen(c -> c.addProperty("seconds", 4)))),
                new Line(Icon.LOOP, say("face_stays"), "", () -> does("face", what.andThen(c -> c.addProperty("stays", true))))));
    }

    private void things() {
        List<Line> out = new ArrayList<>();
        boolean me = who.equals(Cue.PLAYER);
        if (!me) {
            out.add(new Line(Icon.COLLECT, say("hold"), "", () -> thing("hold", c -> {})));
            out.add(new Line(Icon.THING, say("empty"), "", () -> does("hold", c -> c.remove("item"))));
            out.add(Line.GAP);
        }
        for (String p : people(true)) {
            if (p.equals(who)) continue;
            if (!me) out.add(new Line(Icon.GIVE, say("give_held", name(p)), "", () -> does("give", c -> {
                c.addProperty("to", p);
                c.remove("item");
            })));
            out.add(new Line(Icon.GIVE, say("give", name(p)), "", () -> thing("give", c -> c.addProperty("to", p))));
        }
        for (String p : people(true)) {
            if (p.equals(who)) continue;
            out.add(new Line(Icon.COLLECT, say("take", name(p)), "", () -> thing("take", c -> c.addProperty("to", p))));
        }
        if (!me) {
            out.add(Line.GAP);
            out.add(new Line(Icon.COLLECT, say("pick"), "", this::pick));
            out.add(new Line(Icon.COLLECT, say("pick_other"), "", () -> thing("use", How.TAKE)));
            out.add(new Line(Icon.THING, say("put"), "", () -> thing("use", How.PUT)));
        }
        other(out, this::things, true);
        open(out);
    }

    // --- what comes of it ---

    private void does(String act, Consumer<JsonObject> more) {
        hand.does(act, apart, c -> {
            own(c);
            more.accept(c);
        });
        apart = false; // the rest goes on in the same part
    }

    /** Whoever says the line needs no name there. */
    private void own(JsonObject c) {
        if (!CuePieces.fits(c, "who")) return;
        Laid l = hand.laid();
        boolean says = l != null && l.said() && who.equals(DialogueGraph.text(on.graph.node(l.row().node()), "speaker"));
        if (says) c.remove("who");
        else c.addProperty("who", who);
    }

    private void thing(String act, Consumer<JsonObject> more) {
        TalkInk was = hand.ink;
        ThingScreen.id(List.of(ThingShelf.Tab.ITEM), "", item -> {
            hand.ink = was;
            does(act, c -> {
                c.addProperty("item", item);
                more.accept(c);
            });
        });
    }

    private void dress() {
        List<Line> out = new ArrayList<>();
        out.add(new Line(Icon.NPC, say("dress"), "", this::looks));
        out.add(new Line(Icon.UNDO, say("dress_off"), "", () -> looks(null)));
        if (!who.equals(Cue.PLAYER)) {
            out.add(Line.GAP);
            out.add(new Line(Icon.THING, say("wear"), "", this::clothes));
            out.add(new Line(Icon.THING, say("bare"), "", () -> wears(null)));
        }
        other(out, this::dress, true);
        open(out);
    }

    /** Another look, chosen by its picture. */
    private void looks() {
        TalkInk was = hand.ink;
        String whose = who.equals(Cue.PLAYER) ? Hero.ME : who;
        Clothing.ask(on.session, on.tree.ns, whose, Clothing.now(whose), model -> {
            hand.ink = was;
            looks(model);
        });
    }

    /** null: as usual again. */
    private void looks(JsonObject model) {
        JsonObject dress = new JsonObject();
        dress.addProperty("type", "dress");
        if (!who.equals(Cue.PLAYER)) dress.addProperty("npc", who);
        if (model != null) dress.add("model", model);
        JsonArray deeds = new JsonArray();
        deeds.add(dress);
        does("wear", c -> c.add("do", deeds));
    }

    private void clothes() {
        TalkInk was = hand.ink;
        ThingScreen.id(List.of(ThingShelf.Tab.WEAR), "", item -> {
            hand.ink = was;
            wears(item);
        });
    }

    /** Stays on after the talk, so it is something that happens in the story; null: takes everything off. */
    private void wears(String item) {
        JsonObject wear = new JsonObject();
        wear.addProperty("type", "wear");
        wear.addProperty("npc", who);
        JsonArray all = new JsonArray(), deeds = new JsonArray();
        if (item != null) all.add(item);
        if (item != null) wear.add("wears", all);
        deeds.add(wear);
        does("wear", c -> c.add("do", deeds));
    }

    /** The block or the thing itself, shown in the world. */
    private void pick() {
        TalkInk was = hand.ink;
        point(false, false, marks -> {
            hand.ink = was;
            does("use", c -> {
                c.remove("item");
                aim(c, marks.get(0).block().getCenter());
                c.addProperty("how", How.TAKE.id);
            });
        });
    }

    /** Which thing, and then at which block. */
    private void thing(String act, How how) {
        TalkInk was = hand.ink;
        ThingScreen.id(List.of(ThingShelf.Tab.ITEM), "", item -> point(false, false, marks -> {
            hand.ink = was;
            does(act, c -> {
                c.addProperty("item", item);
                aim(c, marks.get(0).block().getCenter());
                c.addProperty("how", how.id);
            });
        }));
    }

    private void aim(JsonObject c, Vec3 at) {
        c.remove("to");
        c.add("pos", PointOut.local(FormEdit.frame(on.session, on.tree, c), at));
    }

    private void point(boolean many, boolean acts, Consumer<List<PointOut.Mark>> then) {
        on.session.point.start(on, many, acts, new JsonArray(), then);
    }

    /** A place in the world; for going there may be several, and something is done at each. */
    private void shown(String act) {
        TalkInk was = hand.ink;
        boolean way = act.equals("go");
        point(way, way, marks -> {
            hand.ink = was;
            for (int i = 0; i < marks.size(); i++) {
                PointOut.Mark m = marks.get(i);
                boolean uses = way && m.how() != How.GO, more = i < marks.size() - 1;
                does(uses ? "use" : act, c -> {
                    Vec3 at = m.at();
                    aim(c, act.equals("look") ? at.add(0, 0.5, 0) : at);
                    if (!uses) return;
                    c.addProperty("how", m.how().id);
                    if (more && m.how().lasts()) c.addProperty("seconds", RESTS);
                });
            }
        });
    }

    // --- in the form ---

    /** A click on the place or the person of something that is there already asks the same. */
    boolean field(DocTree.Row r) {
        if (!r.path().matches(".*acts\\[\\d+]\\.(to|pos)") || !r.parent().isJsonObject()) return false;
        JsonObject c = r.parent().getAsJsonObject();
        String act = CuePieces.act(c);
        if (!act.matches("go|look|come|leave")) return false;
        begin(false);
        List<Line> out = new ArrayList<>();
        out.add(new Line(Icon.WALK, say("place"), "", () -> point(false, false, marks -> hand.change(() -> {
            Vec3 at = marks.get(0).at();
            aim(c, act.equals("look") ? at.add(0, 0.5, 0) : at);
        }))));
        if (!act.equals("come")) for (String p : people(true)) if (!p.equals(who)) out.add(whom(c, p));
        if (act.equals("look")) {
            out.add(whom(c, Cue.AWAY));
            out.add(whom(c, Cue.DOWN));
        }
        open(out);
        return true;
    }

    private Line whom(JsonObject c, String person) {
        return new Line(Icon.NPC, name(person), "", () -> hand.change(() -> {
            c.remove("pos");
            c.remove("anchor");
            c.addProperty("to", person);
        }));
    }
}
